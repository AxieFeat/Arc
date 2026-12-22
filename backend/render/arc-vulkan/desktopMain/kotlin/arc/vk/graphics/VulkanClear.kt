package arc.vk.graphics

import arc.graphics.ColorWriteMask
import arc.graphics.CompareFunction
import arc.graphics.DepthState
import arc.graphics.DrawerMode
import arc.graphics.PixelRect
import arc.graphics.StencilOperation
import arc.graphics.StencilState
import arc.graphics.intersect
import arc.util.pattern.Cleanable
import arc.vk.graphics.vertex.VulkanVertexLayout
import arc.vk.shader.VulkanProgram
import arc.vk.shader.VulkanShaderSource
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_COLOR_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_DEPTH_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_STENCIL_BIT
import org.lwjgl.vulkan.VK10.vkCmdClearAttachments
import org.lwjgl.vulkan.VK10.vkCmdDraw
import org.lwjgl.vulkan.VkClearAttachment
import org.lwjgl.vulkan.VkClearRect

internal class VulkanClear(private val context: VkRenderContext, private val encoder: VulkanEncoder) : Cleanable {

    private val command get() = context.frame.command
    private val maskedClear = mutableMapOf<Int, VulkanProgram>()

    private val VulkanAttachments.clip get() = context.scissor?.intersect(bounds) ?: bounds

    fun clear(color: Boolean, depth: Boolean, stencil: Boolean) {
        val target = context.attachments
        val clip = target.clip
        if (clip.isEmpty) return

        val state = context.state
        val mask = if (color) state.mask else ColorWriteMask.NONE
        val clearColor = mask != ColorWriteMask.NONE
        val clearDepth = target.pass.depth && depth && state.depth.writeEnabled
        val stencilMask = if (target.pass.depth && stencil) state.stencil.writeMask and 0xFF else 0
        if (!clearColor && !clearDepth && stencilMask == 0) return

        // vkCmdClearAttachments ignores color and stencil write masks.
        if (clearColor && mask != ColorWriteMask.ALL || stencilMask in 1..254) {
            clearMasked(target, clip, mask, clearDepth, stencilMask)
            return
        }

        // A full clear at pass entry avoids reading the previous color and depth contents.
        if (target.canClearOnLoad(encoder.active, clip, clearColor, clearDepth, stencilMask)) {
            encoder.beginClearPass(target)
        } else {
            encoder.beginPass(target)
            clearAttachments(clip, clearColor, clearDepth, stencilMask)
        }
    }

    private fun clearAttachments(clip: PixelRect, clearColor: Boolean, clearDepth: Boolean, stencilMask: Int) {
        MemoryStack.stackPush().use { stack ->
            val outputs = context.attachments.pass.config.colors
            val attachments = VkClearAttachment.calloc(outputs + 1, stack)
            var count = 0
            if (clearColor) {
                for (output in 0 until outputs) {
                    val attachment = attachments[count++].aspectMask(VK_IMAGE_ASPECT_COLOR_BIT).colorAttachment(output)
                    for (i in 0..3) {
                        attachment.clearValue().color().float32(i, context.clearValue[i])
                    }
                }
            }
            if (clearDepth || stencilMask != 0) {
                var aspect = if (clearDepth) VK_IMAGE_ASPECT_DEPTH_BIT else 0
                if (stencilMask != 0) aspect = aspect or VK_IMAGE_ASPECT_STENCIL_BIT
                attachments[count++].aspectMask(aspect).clearValue().depthStencil().set(1f, 0)
            }

            val region = VkClearRect.calloc(1, stack).layerCount(1)
            region.rect().offset().set(clip.x, clip.y)
            region.rect().extent().set(clip.width, clip.height)
            vkCmdClearAttachments(command, attachments.limit(count), region)
        }
    }

    private fun clearMasked(target: VulkanAttachments, clip: PixelRect, mask: ColorWriteMask, depth: Boolean, stencilMask: Int) {
        val state = VulkanState(
            depth = DepthState(depth, depth, CompareFunction.ALWAYS),
            mask = mask,
            stencil = StencilState(enabled = stencilMask != 0, writeMask = stencilMask, pass = StencilOperation.REPLACE)
        )
        val count = target.pass.config.colors
        val program = maskedClear.getOrPut(count) {
            val outputs = (0 until count).joinToString("\n") { "layout(location=$it) out vec4 color$it;" }
            val writes = (0 until count).joinToString("\n") { "color$it = clearColor;" }
            val fragment = "uniform vec4 clearColor;\n$outputs\nvoid main() { $writes }"
            VulkanProgram(context.gpu, VulkanShaderSource(CLEAR_VERTEX, fragment, context.gpu.physical.limits.maxPushConstantsSize()))
        }
        checkNotNull(program.values).edit {
            for (i in 0..3) {
                putFloat(4 * i, context.clearValue[i])
            }
        }

        MemoryStack.stackPush().use { stack ->
            val next = program.pipeline(target.pass, VulkanVertexLayout.EMPTY, DrawerMode.TRIANGLES, state)
            encoder.bindPipeline(stack, next, program)
            encoder.setDynamicState(stack, target.bounds, clip, state.stencil)
            vkCmdDraw(command, 3, 1, 0, 0)
        }
    }

    override fun cleanup() {
        maskedClear.values.forEach { it.cleanup() }
    }

    companion object {

        private const val CLEAR_VERTEX = """
            void main() {
                vec2 uv = vec2((gl_VertexIndex << 1) & 2, gl_VertexIndex & 2);
                gl_Position = vec4(uv * 2.0 - 1.0, 1.0, 1.0);
            }
        """
    }
}

private fun VulkanAttachments.canClearOnLoad(
    active: VulkanAttachments?,
    clip: PixelRect,
    color: Boolean,
    depth: Boolean,
    stencilMask: Int
): Boolean {
    if (active != null || clip != bounds || !color) return false
    return (depth || !pass.depth) && stencilMask == 0
}
