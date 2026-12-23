package arc.vk.graphics

import arc.graphics.GeometryDraw
import arc.graphics.PixelRect
import arc.graphics.StencilState
import arc.graphics.intersect
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexLayout
import arc.util.pattern.Cleanable
import arc.vk.graphics.vertex.VkVertexBuffer
import arc.vk.graphics.vertex.VulkanGeometryBindings
import arc.vk.graphics.vertex.VulkanVertexLayout
import arc.vk.shader.VulkanProgram
import arc.vk.shader.VulkanUniformValues
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VK12
import org.lwjgl.vulkan.VkRect2D
import org.lwjgl.vulkan.VkViewport

@Suppress("TooManyFunctions") // Draw commands share one active command buffer.
internal class VulkanEncoder(private val context: VkRenderContext) : Cleanable {

    private val command get() = context.frame.command
    private val VulkanAttachments.clip get() = context.scissor?.intersect(bounds) ?: bounds

    var active: VulkanAttachments? = null
        private set
    private var pipeline = VK10.VK_NULL_HANDLE
    private var descriptorSet = VK10.VK_NULL_HANDLE
    private var descriptorLayout = VK10.VK_NULL_HANDLE
    private var dynamicOffset = -1
    private var pushed: VulkanUniformValues? = null
    private var computeWords: IntArray? = null
    private val geometry = VulkanGeometryBindings()
    private var viewport: PixelRect? = null
    private var scissor: PixelRect? = null
    private var stencil: StencilState? = null
    private val layouts = mutableMapOf<VertexLayout, VulkanVertexLayout>()
    val clearing = VulkanClear(context, this)
    val compute = VulkanComputeState()

    fun reset() {
        pipeline = VK10.VK_NULL_HANDLE
        descriptorSet = VK10.VK_NULL_HANDLE
        invalidatePushConstants()
        compute.reset()
        geometry.reset()
        viewport = null
        scissor = null
        stencil = null
    }

    fun endPass() {
        if (active == null) return

        VK10.vkCmdEndRenderPass(command)
        active = null
    }

    fun beginClearPass(target: VulkanAttachments) {
        target.begin(command, context.clearPass(target.pass), context.clearValue)
        active = target
    }

    fun beginPass(target: VulkanAttachments) {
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
            VK10.vkCmdBindPipeline(command, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, next)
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
            val input = program.vertexInput(buffer.layout)
            val handle = if (input.bindings.isNotEmpty()) buffer.useHandle() else {
                buffer.checkOpen()
                VK10.VK_NULL_HANDLE
            }
            val next = program.pipeline(target.pass, input, buffer.mode, context.state)
            bindPipeline(stack, next, program)
            setDynamicState(stack, area, clip, context.state.stencil)

            if (handle != VK10.VK_NULL_HANDLE) geometry.bindSingle(command, stack, handle)
            VK10.vkCmdDraw(command, buffer.vertices, 1, 0, 0)
        }
    }

    fun draw(program: VulkanProgram, draw: GeometryDraw) {
        val target = context.attachments
        val area = context.viewport
        val clip = target.clip
        if (area.isEmpty || clip.isEmpty) return

        MemoryStack.stackPush().use { stack ->
            val layout = layouts.getOrPut(draw.layout) { VulkanVertexLayout(draw.layout) }
            val input = program.vertexInput(layout)
            val next = program.pipeline(target.pass, input, draw.mesh.mode, context.state, context.device.statistics)
            prepareStreams(input, draw)
            val indices = draw.mesh.indices
            val indexBuffer = (indices?.range?.buffer as? VkGraphicsBuffer)?.useHandle()
            val records = draw.indirect
            val arguments = (records?.arguments?.buffer as? VkGraphicsBuffer)?.useHandle()
            val counter = (records?.count?.buffer as? VkGraphicsBuffer)?.useHandle()

            bindPipeline(stack, next, program)
            setDynamicState(stack, area, clip, context.state.stencil)
            geometry.bind(command, stack, input)
            if (indices != null) {
                val type = if (indices.type == IndexType.UINT16) VK10.VK_INDEX_TYPE_UINT16 else VK10.VK_INDEX_TYPE_UINT32
                geometry.bindIndices(command, checkNotNull(indexBuffer), indices.range.offset, type)
                if (records == null) {
                    val first = indices.firstIndex + draw.section.first
                    VK10.vkCmdDrawIndexed(command, draw.section.count, draw.count, first, indices.baseVertex, draw.firstInstance)
                } else if (counter == null) {
                    VK10.vkCmdDrawIndexedIndirect(command, checkNotNull(arguments), records.arguments.offset, records.capacity, records.stride)
                } else {
                    VK12.vkCmdDrawIndexedIndirectCount(
                        command, checkNotNull(arguments), records.arguments.offset, counter, checkNotNull(records.count).offset,
                        records.capacity, records.stride
                    )
                }
            } else {
                VK10.vkCmdDraw(command, draw.section.count, draw.count, draw.section.first, draw.firstInstance)
            }
            context.device.statistics.recordDraw(if (records == null) draw.count else 0)
        }
    }

    private fun prepareStreams(input: VulkanVertexLayout, draw: GeometryDraw) {
        geometry.prepare(input.bindingLimit)
        val active = input.bindings
        var next = 0
        draw.mesh.vertices.forEachIndexed { index, buffer ->
            val used = next < active.size && active[next].index == index
            if (used) next++
            when (buffer) {
                is VertexBufferView -> {
                    val storage = buffer.range.buffer as VkGraphicsBuffer
                    // Common validation checked ownership, liveness and initialized ranges for every borrowed view.
                    if (used) geometry.set(index, storage.useHandle(), buffer.range.offset)
                }
                is VkVertexBuffer -> {
                    if (used) geometry.set(index, buffer.useHandle()) else buffer.checkOpen()
                }
                else -> {
                    error("Foreign vertex buffer")
                }
            }
        }
        draw.instances?.let {
            val index = draw.mesh.vertices.size
            val storage = it.range.buffer as VkGraphicsBuffer
            if (next < active.size && active[next].index == index) geometry.set(index, storage.useHandle(), it.range.offset)
        }
    }

    fun bindPipeline(stack: MemoryStack, next: Long, program: VulkanProgram) {
        // Texture uploads and image layout transitions must happen outside the render pass.
        context.frame.descriptors.bind(context, program, stack)
        beginPass(context.attachments)

        if (next != pipeline) {
            VK10.vkCmdBindPipeline(command, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, next)
            pipeline = next
        }
    }

    fun pushConstants(program: VulkanProgram) {
        val values = checkNotNull(program.values)
        if (pushed === values && !values.words.dirty) return

        // Values are program-owned, so identical native layout ranges do not alias different shader contents.
        values.push(command, program.layout, program.stages)
        pushed = values
        computeWords = null
    }

    /** Each compute program owns its snapshot; caller arrays can be mutated immediately after dispatch. */
    fun pushCompute(layout: Long, snapshot: IntArray, values: IntArray) {
        if (computeWords === snapshot && values.contentEquals(snapshot)) return
        values.copyInto(snapshot)
        VK10.vkCmdPushConstants(command, layout, VK10.VK_SHADER_STAGE_COMPUTE_BIT, 0, snapshot)
        computeWords = snapshot
        pushed = null
    }

    /** Do not assume compatible push ranges across externally recorded or procedural commands. */
    fun invalidatePushConstants() {
        pushed = null
        computeWords = null
    }

    fun bindDescriptors(stack: MemoryStack, layout: Long, set: Long, offset: Int = -1) {
        if (descriptorSet == set && descriptorLayout == layout && dynamicOffset == offset) return
        val offsets = if (offset >= 0) stack.ints(offset) else null
        VK10.vkCmdBindDescriptorSets(command, VK10.VK_PIPELINE_BIND_POINT_GRAPHICS, layout, 0, stack.longs(set), offsets)
        descriptorSet = set
        descriptorLayout = layout
        dynamicOffset = offset
    }

    fun setDynamicState(stack: MemoryStack, area: PixelRect, clip: PixelRect, test: StencilState) {
        if (area != viewport) {
            val value = VkViewport.calloc(1, stack)
                .x(area.x.toFloat())
                .y(area.y.toFloat())
                .width(area.width.toFloat())
                .height(area.height.toFloat())
                .maxDepth(1f)
            VK10.vkCmdSetViewport(command, 0, value)
            viewport = area
        }
        if (clip != scissor) {
            val value = VkRect2D.calloc(1, stack)
            value.offset().set(clip.x, clip.y)
            value.extent().set(clip.width, clip.height)
            VK10.vkCmdSetScissor(command, 0, value)
            scissor = clip
        }
        val previous = stencil
        if (previous !== test) {
            if (previous == null || previous.reference != test.reference) {
                VK10.vkCmdSetStencilReference(command, VK10.VK_STENCIL_FACE_FRONT_AND_BACK, test.reference)
            }
            if (previous == null || previous.compareMask != test.compareMask) {
                VK10.vkCmdSetStencilCompareMask(command, VK10.VK_STENCIL_FACE_FRONT_AND_BACK, test.compareMask)
            }
            if (previous == null || previous.writeMask != test.writeMask) {
                VK10.vkCmdSetStencilWriteMask(command, VK10.VK_STENCIL_FACE_FRONT_AND_BACK, test.writeMask)
            }
            stencil = test
        }
    }

    override fun cleanup() {
        clearing.cleanup()
    }
}
