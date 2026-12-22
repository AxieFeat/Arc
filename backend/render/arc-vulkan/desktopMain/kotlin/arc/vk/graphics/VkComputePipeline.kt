package arc.vk.graphics

import arc.graphics.ComputeBinding
import arc.graphics.ComputePipeline
import arc.graphics.ComputeResource
import arc.graphics.SampledImage
import arc.graphics.StorageAccess
import arc.graphics.StorageBuffer
import arc.graphics.TextureSampling
import arc.vk.texture.VkSampledTexture
import arc.vk.util.VkUtils.asLimit
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10 as VK
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkComputePipelineCreateInfo
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo
import org.lwjgl.vulkan.VkMemoryBarrier
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo
import org.lwjgl.vulkan.VkPushConstantRange

internal class VkComputePipeline(
    source: String,
    private val bindings: List<ComputeBinding>,
    private val words: Int
) : VkResource(), ComputePipeline {

    private val limits = device.physical.limits
    private val storageImageSlots = bindings.indices.filter { bindings[it].image }.toIntArray()
    private val table = VulkanComputeBindings(device.handle, bindings)
    private var descriptors = 0L
    private var layout = 0L
    private var pipeline = 0L

    init {
        require(words in 0..limits.maxPushConstantsSize().asLimit() / Int.SIZE_BYTES)
        require(bindings.count { it.image } <= limits.maxPerStageDescriptorStorageImages().asLimit())
        require(bindings.count { !it.image && !it.sampled } <= context.capabilities.maxStorageBuffers)
        require(bindings.count { it.sampled } <= context.capabilities.maxTextureUnits)
        MemoryStack.stackPush().use { stack ->
            val shader = device.handle.computeModule(stack, source)
            try {
                createLayout(stack)
                val info = VkComputePipelineCreateInfo.calloc(1, stack).`sType$Default`().layout(layout)
                info.stage().`sType$Default`().stage(VK.VK_SHADER_STAGE_COMPUTE_BIT).module(shader).pName(stack.UTF8("main"))
                val result = stack.mallocLong(1)
                vkCheck(VK.vkCreateComputePipelines(device.handle, 0, info, null, result), "Create compute pipeline")
                pipeline = result[0]
                device.track(this)
            } catch (failure: Throwable) {
                destroy()
                throw failure
            } finally {
                VK.vkDestroyShaderModule(device.handle, shader, null)
            }
        }
    }

    private fun createLayout(stack: MemoryStack) {
        val entries = VkDescriptorSetLayoutBinding.calloc(bindings.size, stack)
        for (i in bindings.indices) {
            entries[i].binding(i).descriptorCount(1).descriptorType(table.type(i)).stageFlags(VK.VK_SHADER_STAGE_COMPUTE_BIT)
        }
        val set = VkDescriptorSetLayoutCreateInfo.calloc(stack).`sType$Default`().pBindings(entries)
        val result = stack.mallocLong(1)
        vkCheck(VK.vkCreateDescriptorSetLayout(device.handle, set, null, result), "Compute descriptors")
        descriptors = result[0]
        val info = VkPipelineLayoutCreateInfo.calloc(stack).`sType$Default`().pSetLayouts(stack.longs(descriptors))
        if (words > 0) {
            val range = VkPushConstantRange.calloc(1, stack).stageFlags(VK.VK_SHADER_STAGE_COMPUTE_BIT).size(words * Int.SIZE_BYTES)
            info.pPushConstantRanges(range)
        }
        vkCheck(VK.vkCreatePipelineLayout(device.handle, info, null, result), "Compute layout")
        layout = result[0]
    }

    override fun dispatch(resources: List<ComputeResource>, groupsX: Int, groupsY: Int, groupsZ: Int, constants: IntArray) {
        checkOpen()
        require(resources.size == bindings.size && constants.size == words)
        require(groupsX in 0..limits.maxComputeWorkGroupCount(0).asLimit())
        require(groupsY in 0..limits.maxComputeWorkGroupCount(1).asLimit())
        require(groupsZ in 0..limits.maxComputeWorkGroupCount(2).asLimit())
        if (groupsX == 0 || groupsY == 0 || groupsZ == 0) return

        val frame = context.transferFrame
        val command = frame.command
        MemoryStack.stackPush().use { stack ->
            for (i in bindings.indices) {
                resolve(command, i, resources)
            }
            val set = table.acquire(stack, frame.descriptors, descriptors)
            dependency(stack, command, true)
            VK.vkCmdBindPipeline(command, VK.VK_PIPELINE_BIND_POINT_COMPUTE, pipeline)
            VK.vkCmdBindDescriptorSets(command, VK.VK_PIPELINE_BIND_POINT_COMPUTE, layout, 0, stack.longs(set), null)
            if (words > 0) {
                val values = stack.mallocInt(words).put(constants).flip()
                context.encoder.invalidatePushConstants()
                VK.vkCmdPushConstants(command, layout, VK.VK_SHADER_STAGE_COMPUTE_BIT, 0, values)
            }
            VK.vkCmdDispatch(command, groupsX, groupsY, groupsZ)
            dependency(stack, command, false)
            resources.forEachIndexed { index, resource ->
                if (bindings[index].access != StorageAccess.READ) publish(resource)
            }
        }
    }

    private fun resolve(command: VkCommandBuffer, index: Int, resources: List<ComputeResource>) {
        val binding = bindings[index]
        val resource = resources[index]
        if (binding.sampled) {
            require(resource is SampledImage)
            resolveSample(index, resource, resources)
        } else if (binding.image) {
            require(resource is VkStorageImage && resource.resourceGeneration == resourceGeneration)
            require(resource.initialized || binding.access == StorageAccess.WRITE)
            table.image(index, resource.storage(command), VK.VK_NULL_HANDLE, VK.VK_IMAGE_LAYOUT_GENERAL)
        } else {
            require(resource is StorageBuffer)
            val (buffer, offset, size) = resource.range
            require(buffer is VkGraphicsBuffer && buffer.device === context.device)
            require(offset % limits.minStorageBufferOffsetAlignment() == 0L && size <= limits.maxStorageBufferRange().toUInt().toLong())
            if (binding.access != StorageAccess.WRITE) buffer.requireInitialized(offset, size)
            table.buffer(index, buffer.useHandle(), offset, size)
        }
    }

    private fun resolveSample(index: Int, image: SampledImage, resources: List<ComputeResource>) {
        val texture = image.texture
        val sampler = image.sampler
        require(texture is VkSampledTexture && texture.resourceGeneration == resourceGeneration)
        require(sampler is VkTextureSampler && sampler.resourceGeneration == resourceGeneration)
        require(!texture.depth || sampler.sampling == TextureSampling.NEAREST)
        sampler.checkOpen()
        if (texture is VkStorageImage && storageImageSlots.any { resources[it] === texture }) {
            // Its storage descriptor records the single GENERAL transition before dispatch, in either binding order.
            table.image(index, texture.storageSampleView, sampler.handle, VK.VK_IMAGE_LAYOUT_GENERAL)
        } else {
            table.image(index, texture.prepare().sampleView, sampler.handle, VK.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
        }
    }

    private fun publish(resource: ComputeResource) {
        when (resource) {
            is VkStorageImage -> resource.initialized = true
            is StorageBuffer -> with(resource.range) { (buffer as VkGraphicsBuffer).markWritten(offset, size) }
            else -> error("Invalid storage resource")
        }
    }

    private fun dependency(stack: MemoryStack, command: VkCommandBuffer, before: Boolean) {
        val access = VK.VK_ACCESS_MEMORY_WRITE_BIT or VK.VK_ACCESS_MEMORY_READ_BIT
        val shader = VK.VK_ACCESS_SHADER_WRITE_BIT or VK.VK_ACCESS_SHADER_READ_BIT
        val compute = VK.VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT
        val all = VK.VK_PIPELINE_STAGE_ALL_COMMANDS_BIT
        val barrier = VkMemoryBarrier.calloc(1, stack).`sType$Default`()
            .srcAccessMask(if (before) access else shader)
            .dstAccessMask(if (before) shader else access)
        VK.vkCmdPipelineBarrier(command, if (before) all else compute, if (before) compute else all, 0, barrier, null, null)
    }

    override fun destroy() {
        VK.vkDestroyPipeline(device.handle, pipeline, null)
        VK.vkDestroyPipelineLayout(device.handle, layout, null)
        VK.vkDestroyDescriptorSetLayout(device.handle, descriptors, null)
    }
}
