package arc.vk.graphics

import arc.graphics.DrawerMode
import arc.graphics.SurfaceData
import arc.graphics.SurfaceProgram
import arc.graphics.SurfaceStages
import arc.graphics.TextureSampling
import arc.vk.device.VulkanBuffer
import arc.vk.graphics.vertex.VulkanVertexLayout
import arc.vk.texture.VkTexture
import arc.vk.util.VkUtils.asLimit
import java.nio.ByteBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.EXTMeshShader as Mesh
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkMemoryBarrier

/**
 * Dynamic outputs are private to each in-flight frame. Material resources are shared.
 */
@Suppress("MagicNumber") // Indices correspond to the procedural shader bindings.
internal class VkSurfaceProgram(stages: SurfaceStages, data: SurfaceData) : VkResource(), SurfaceProgram {

    private val images = mutableListOf<VkTexture>()
    private var sampler: VkTextureSampler? = null
    private val buffers = mutableListOf<VulkanBuffer>()
    private val outputs = mutableListOf<VulkanBuffer>()
    private val parameterWords = data.parameterWords
    private val table = VkSurfaceBindings(device.handle, images, buffers, outputs, parameterWords)
    private val modules = mutableMapOf<Int, Long>()
    private val pipelines = mutableMapOf<VulkanPipelineKey, Long>()
    private val mesh = stages.mesh != null
    private val separate = data.separateQueue
    private val groups = data.groups
    private var lastKey: VulkanPipelineKey? = null
    private var lastPipeline = 0L
    private var updated = -1L
    private var kernel = 0L
    private var prepared = false

    override val allocatedBytes: Long
        get() = buffers.sumOf { it.allocatedBytes } + outputs.sumOf { it.allocatedBytes } + images.sumOf { it.allocatedBytes }

    init {
        val caps = context.capabilities
        stages.validate(caps.stages)
        require(parameterWords * 4 <= device.physical.limits.maxPushConstantsSize())
        require(!separate || caps.stages.computeQueue)
        require(data.table.size == 1 || caps.stages.storageTable)
        require(data.table.size < caps.maxStorageBuffers)
        require(data.textures.isEmpty() || caps.stages.textureTable)
        require(data.textures.size <= caps.maxTextureUnits)
        require(data.textures.size + data.table.size + 1L <= device.physical.limits.maxPerStageResources().asLimit())
        val limit = checkNotNull(caps.maxTextureDimension)
        require(data.textures.all { it.width <= limit && it.height <= limit })
        require(data.words * 4L <= caps.maxStorageBufferRange && data.table.all { it.size * 4L <= caps.maxStorageBufferRange })
        require(groups.toUInt() <= device.physical.limits.maxComputeWorkGroupCount(0).toUInt())
        try {
            repeat(table.sets.size) {
                outputs += VulkanBuffer(device, data.words * 4, VK.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, deviceOnly = true)
            }
            for (values in data.table) {
                val buffer = VulkanBuffer(device, Math.multiplyExact(values.size, 4), VK.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT)
                buffers += buffer
                buffer.mapped.asIntBuffer().put(values)
                buffer.flush(buffer.size)
            }
            if (data.textures.isNotEmpty()) {
                sampler = VkTextureSampler(TextureSampling.NEAREST)
                for (image in data.textures) {
                    images += VkTexture(image.width, image.height, ByteBuffer.wrap(image.pixels), false)
                }
            }
            MemoryStack.stackPush().use { stack ->
                table.create(stack)
                kernel = VkSurfaceCompiler(device.handle, stack).compile(stages, data.kernel, table.layout, modules)
            }
            device.track(this)
        } catch (failure: Throwable) {
            destroy()
            throw failure
        }
    }

    override fun update(parameters: IntArray) {
        checkOpen()
        require(parameterWords > 0 && parameters.size == parameterWords)
        check(updated != device.serial) { "Surface already updated for this frame" }
        MemoryStack.stackPush().use { stack ->
            prepare(stack, table.sets[context.frameIndex], parameters)
        }
        updated = device.serial
    }

    private fun prepare(stack: MemoryStack, set: Long, parameters: IntArray? = null) {
        val frame = context.transferFrame
        if (!prepared && images.isNotEmpty()) table.sets.forEach { table.uploadImages(stack, it, sampler) }
        if (separate) {
            frame.compute(stack) { command -> dispatch(stack, command, set, parameters) }
        } else {
            dispatch(stack, frame.command, set, parameters)
            val barrier = VkMemoryBarrier.calloc(1, stack).`sType$Default`()
                .srcAccessMask(VK.VK_ACCESS_SHADER_WRITE_BIT)
                .dstAccessMask(VK.VK_ACCESS_SHADER_READ_BIT)
            VK.vkCmdPipelineBarrier(frame.command, VK.VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, 0, barrier, null, null)
        }
        prepared = true
    }

    private fun dispatch(stack: MemoryStack, buffer: VkCommandBuffer, set: Long, parameters: IntArray?) {
        if (separate) {
            // This submission starts a fresh, independent command buffer.
            VK.vkCmdBindPipeline(buffer, VK.VK_PIPELINE_BIND_POINT_COMPUTE, kernel)
            VK.vkCmdBindDescriptorSets(buffer, VK.VK_PIPELINE_BIND_POINT_COMPUTE, table.layout, 0, stack.longs(set), null)
        } else {
            context.encoder.compute.bind(stack, buffer, kernel, table.layout, set)
        }
        if (parameters != null) {
            val values = stack.mallocInt(parameterWords).put(parameters).flip()
            if (!separate) context.encoder.invalidatePushConstants()
            VK.vkCmdPushConstants(buffer, table.layout, VK.VK_SHADER_STAGE_COMPUTE_BIT, 0, values)
        }
        VK.vkCmdDispatch(buffer, groups, 1, 1)
    }

    override fun draw(count: Int) {
        checkOpen()
        require(count in 0..if (mesh) context.capabilities.stages.maxTaskGroups else Int.MAX_VALUE / 3)
        if (count == 0) return
        check(parameterWords == 0 || updated == device.serial) { "Update the surface before drawing this frame" }
        val bindings = table.sets[if (parameterWords == 0) 0 else context.frameIndex]
        val state = context.state.pipelineState()
        val pass = context.attachments.pass
        val previous = lastKey
        if (previous == null || previous.pass !== pass || previous.state != state) {
            val key = VulkanPipelineKey(pass, VulkanVertexLayout.EMPTY, DrawerMode.TRIANGLES, state)
            lastPipeline = pipelines.getOrPut(key) { VulkanPipeline.create(device, key, table.layout, modules) }
            lastKey = key
        }
        MemoryStack.stackPush().use { stack ->
            if (!prepared) prepare(stack, bindings)
            context.encoder.procedural(stack, lastPipeline) {
                val command = context.frame.command
                context.encoder.bindDescriptors(stack, table.layout, bindings)
                if (mesh) Mesh.vkCmdDrawMeshTasksEXT(command, count, 1, 1) else VK.vkCmdDraw(command, count * 3, 1, 0, 0)
                context.device.statistics.recordDraw(1)
            }
        }
    }

    override fun destroy() {
        pipelines.values.forEach { VK.vkDestroyPipeline(device.handle, it, null) }
        modules.values.forEach { VK.vkDestroyShaderModule(device.handle, it, null) }
        VK.vkDestroyPipeline(device.handle, kernel, null)
        table.destroy()
        outputs.forEach { it.cleanup() }
        buffers.forEach { it.cleanup() }
        images.forEach { it.cleanup() }
        sampler?.cleanup()
    }
}
