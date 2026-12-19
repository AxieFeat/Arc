package arc.vk.graphics

import arc.graphics.ColorWriteMask
import arc.graphics.CompareFunction
import arc.graphics.DepthState
import arc.graphics.DrawerMode
import arc.graphics.GeometryDraw
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexLayout
import arc.graphics.PixelRect
import arc.graphics.StencilOperation
import arc.graphics.StencilState
import arc.graphics.intersect
import arc.util.pattern.Cleanable
import arc.vk.graphics.vertex.VkVertexBuffer
import arc.vk.graphics.vertex.VulkanVertexLayout
import arc.vk.shader.VulkanProgram
import arc.vk.shader.VulkanShaderSource
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_COLOR_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_DEPTH_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_STENCIL_BIT
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE
import org.lwjgl.vulkan.VK10.VK_PIPELINE_BIND_POINT_GRAPHICS
import org.lwjgl.vulkan.VK10.VK_STENCIL_FACE_FRONT_AND_BACK
import org.lwjgl.vulkan.VK10.vkCmdBindPipeline
import org.lwjgl.vulkan.VK10.vkCmdBindVertexBuffers
import org.lwjgl.vulkan.VK10.vkCmdClearAttachments
import org.lwjgl.vulkan.VK10.VK_INDEX_TYPE_UINT16
import org.lwjgl.vulkan.VK10.VK_INDEX_TYPE_UINT32
import org.lwjgl.vulkan.VK10.vkCmdBindIndexBuffer
import org.lwjgl.vulkan.VK10.vkCmdDrawIndexed
import org.lwjgl.vulkan.VK10.vkCmdDrawIndexedIndirect
import org.lwjgl.vulkan.VK12.vkCmdDrawIndexedIndirectCount
import org.lwjgl.vulkan.VK10.vkCmdDraw
import org.lwjgl.vulkan.VK10.vkCmdEndRenderPass
import org.lwjgl.vulkan.VK10.vkCmdSetScissor
import org.lwjgl.vulkan.VK10.vkCmdSetStencilCompareMask
import org.lwjgl.vulkan.VK10.vkCmdSetStencilReference
import org.lwjgl.vulkan.VK10.vkCmdSetStencilWriteMask
import org.lwjgl.vulkan.VK10.vkCmdSetViewport
import org.lwjgl.vulkan.VkClearAttachment
import org.lwjgl.vulkan.VkClearRect
import org.lwjgl.vulkan.VkRect2D
import org.lwjgl.vulkan.VkViewport

@Suppress("TooManyFunctions")
internal class VulkanEncoder(private val context: VkRenderContext) : Cleanable {

    private val command get() = context.frame.command
    private val VulkanAttachments.clip get() = context.scissor?.intersect(bounds) ?: bounds

    private var active: VulkanAttachments? = null
    private var pipeline = VK_NULL_HANDLE
    private var vertexBuffer = VK_NULL_HANDLE
    private var viewport: PixelRect? = null
    private var scissor: PixelRect? = null
    private var stencil: StencilState? = null
    private val layouts = mutableMapOf<VertexLayout, VulkanVertexLayout>()
    private val maskedClear = mutableMapOf<Int, VulkanProgram>()

    fun reset() {
        pipeline = VK_NULL_HANDLE
        vertexBuffer = VK_NULL_HANDLE
        viewport = null
        scissor = null
        stencil = null
    }

    fun endPass() {
        if (active == null) return

        vkCmdEndRenderPass(command)
        active = null
    }

    private fun beginPass(target: VulkanAttachments) {
        if (active === target) return

        endPass()
        target.begin(command)
        active = target
    }

    inline fun procedural(stack: MemoryStack, next: Long, record: () -> Unit) {
        val target = context.attachments
        val clip = target.clip
        if (context.viewport.isEmpty || clip.isEmpty) return
        beginPass(target)
        if (next != pipeline) {
            vkCmdBindPipeline(command, VK_PIPELINE_BIND_POINT_GRAPHICS, next)
            pipeline = next
        }
        setDynamicState(stack, context.viewport, clip, context.state.stencil)
        record()
    }

    fun draw(program: VulkanProgram, buffer: VkVertexBuffer) {
        val target = context.attachments
        val area = context.viewport
        val clip = target.clip
        if (area.isEmpty || clip.isEmpty) return

        MemoryStack.stackPush().use { stack ->
            val handle = buffer.useHandle()
            val next = program.pipeline(target.pass, buffer.layout, buffer.mode, context.state)
            bindPipeline(stack, next, program)
            setDynamicState(stack, area, clip, context.state.stencil)

            if (vertexBuffer != handle) {
                vkCmdBindVertexBuffers(command, 0, stack.longs(handle), stack.longs(0L))
                vertexBuffer = handle
            }
            vkCmdDraw(command, buffer.vertices, 1, 0, 0)
        }
    }

    fun draw(program: VulkanProgram, draw: GeometryDraw) {
        val target = context.attachments
        val area = context.viewport
        val clip = target.clip
        if (area.isEmpty || clip.isEmpty) return

        MemoryStack.stackPush().use { stack ->
            val layout = layouts.getOrPut(draw.layout) { VulkanVertexLayout(draw.layout) }
            val next = program.pipeline(target.pass, layout, draw.mesh.mode, context.state, context.device.statistics)
            val handles = stack.mallocLong(layout.bindings.size)
            val offsets = stack.callocLong(layout.bindings.size)
            draw.mesh.vertices.forEachIndexed { index, buffer ->
                when (buffer) {
                    is VertexBufferView -> {
                        handles.put(index, (buffer.range.buffer as VkGraphicsBuffer).useHandle())
                        offsets.put(index, buffer.range.offset)
                    }
                    is VkVertexBuffer -> {
                        handles.put(index, buffer.useHandle())
                    }
                    else -> {
                        error("Foreign vertex buffer")
                    }
                }
            }
            draw.instances?.let {
                handles.put(draw.mesh.vertices.size, (it.range.buffer as VkGraphicsBuffer).useHandle())
                offsets.put(draw.mesh.vertices.size, it.range.offset)
            }
            val indices = draw.mesh.indices
            val indexBuffer = (indices?.range?.buffer as? VkGraphicsBuffer)?.useHandle()
            val records = draw.indirect
            val arguments = (records?.arguments?.buffer as? VkGraphicsBuffer)?.useHandle()
            val counter = (records?.count?.buffer as? VkGraphicsBuffer)?.useHandle()

            bindPipeline(stack, next, program)
            setDynamicState(stack, area, clip, context.state.stencil)
            vkCmdBindVertexBuffers(command, 0, handles, offsets)
            vertexBuffer = VK_NULL_HANDLE
            if (indices != null) {
                val type = if (indices.type == IndexType.UINT16) VK_INDEX_TYPE_UINT16 else VK_INDEX_TYPE_UINT32
                vkCmdBindIndexBuffer(command, checkNotNull(indexBuffer), indices.range.offset, type)
                if (records == null) {
                    val first = indices.firstIndex + draw.section.first
                    vkCmdDrawIndexed(command, draw.section.count, draw.count, first, indices.baseVertex, draw.firstInstance)
                } else if (counter == null) {
                    vkCmdDrawIndexedIndirect(command, checkNotNull(arguments), records.arguments.offset, records.capacity, records.stride)
                } else {
                    vkCmdDrawIndexedIndirectCount(
                        command, checkNotNull(arguments), records.arguments.offset, counter, checkNotNull(records.count).offset,
                        records.capacity, records.stride
                    )
                }
            } else {
                vkCmdDraw(command, draw.section.count, draw.count, draw.section.first, draw.firstInstance)
            }
            context.device.statistics.recordDraw(if (records == null) draw.count else 0)
        }
    }

    private fun bindPipeline(stack: MemoryStack, next: Long, program: VulkanProgram) {
        // Texture uploads and image layout transitions must happen outside the render pass.
        context.frame.descriptors.bind(context, program, stack)
        beginPass(context.attachments)

        if (next != pipeline) {
            vkCmdBindPipeline(command, VK_PIPELINE_BIND_POINT_GRAPHICS, next)
            pipeline = next
        }
    }

    private fun setDynamicState(stack: MemoryStack, area: PixelRect, clip: PixelRect, test: StencilState) {
        if (area != viewport) {
            val value = VkViewport.calloc(1, stack)
                .x(area.x.toFloat())
                .y(area.y.toFloat())
                .width(area.width.toFloat())
                .height(area.height.toFloat())
                .maxDepth(1f)
            vkCmdSetViewport(command, 0, value)
            viewport = area
        }
        if (clip != scissor) {
            val value = VkRect2D.calloc(1, stack)
            value.offset().set(clip.x, clip.y)
            value.extent().set(clip.width, clip.height)
            vkCmdSetScissor(command, 0, value)
            scissor = clip
        }
        if (stencil != test) {
            vkCmdSetStencilReference(command, VK_STENCIL_FACE_FRONT_AND_BACK, test.reference)
            vkCmdSetStencilCompareMask(command, VK_STENCIL_FACE_FRONT_AND_BACK, test.compareMask)
            vkCmdSetStencilWriteMask(command, VK_STENCIL_FACE_FRONT_AND_BACK, test.writeMask)
            stencil = test
        }
    }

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
        if (target.canClearOnLoad(active, clip, clearColor, clearDepth, stencilMask)) {
            target.begin(command, context.clearPass(target.pass), context.clearValue)
            active = target
        } else {
            beginPass(target)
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
                    for (i in 0..3) attachment.clearValue().color().float32(i, context.clearValue[i])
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
        for (i in 0..3) program.values!!.putFloat(4 * i, context.clearValue[i])

        MemoryStack.stackPush().use { stack ->
            val next = program.pipeline(target.pass, VulkanVertexLayout.EMPTY, DrawerMode.TRIANGLES, state)
            bindPipeline(stack, next, program)
            setDynamicState(stack, target.bounds, clip, state.stencil)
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
