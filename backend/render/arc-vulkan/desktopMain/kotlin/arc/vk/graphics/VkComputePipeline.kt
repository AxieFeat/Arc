package arc.vk.graphics

import arc.graphics.ComputeBinding
import arc.graphics.ComputePipeline
import arc.graphics.ComputeResource
import arc.graphics.SampledImage
import arc.graphics.TextureSampling
import arc.graphics.StorageAccess
import arc.graphics.StorageBuffer
import arc.graphics.StorageImage
import arc.texture.EmptyTexture
import arc.vk.device.VulkanImage
import arc.vk.texture.VkSampledTexture
import arc.vk.util.VkUtils.asLimit
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.util.shaderc.Shaderc
import org.lwjgl.vulkan.VK10 as VK
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkComputePipelineCreateInfo
import org.lwjgl.vulkan.VkDescriptorBufferInfo
import org.lwjgl.vulkan.VkDescriptorImageInfo
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo
import org.lwjgl.vulkan.VkMemoryBarrier
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo
import org.lwjgl.vulkan.VkPushConstantRange
import org.lwjgl.vulkan.VkShaderModuleCreateInfo
import org.lwjgl.vulkan.VkWriteDescriptorSet

internal class VkStorageImage(val width: Int, val height: Int) : VkResource(), StorageImage, VkSampledTexture {

    override val repeat = false
    private val image = VulkanImage(device, width, height, VK.VK_IMAGE_USAGE_STORAGE_BIT or VK.VK_IMAGE_USAGE_SAMPLED_BIT)
    var initialized = false

    init {
        device.track(this)
    }

    override fun bind() {
        checkOpen()
        context.texture = this
    }

    override fun unbind() {
        checkOpen()
        context.texture = EmptyTexture
    }

    fun storage(command: VkCommandBuffer): Long {
        checkOpen()
        image.transition(command, VK.VK_IMAGE_LAYOUT_GENERAL)
        return image.view
    }

    override fun prepare(): VulkanImage {
        checkOpen()
        check(initialized) { "Uninitialized storage image" }
        if (!image.sampleable) image.transition(context.transferFrame.command, VK.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
        return image
    }

    override fun destroy() = image.cleanup()
}

internal class VkComputePipeline(
    source: String,
    private val bindings: List<ComputeBinding>,
    private val words: Int
) : VkResource(), ComputePipeline {

    private val limits = device.physical.limits
    private var descriptors = 0L
    private var layout = 0L
    private var pipeline = 0L

    init {
        require(words in 0..limits.maxPushConstantsSize().asLimit() / Int.SIZE_BYTES)
        require(bindings.count { it.image } <= limits.maxPerStageDescriptorStorageImages().asLimit())
        require(bindings.count { !it.image && !it.sampled } <= context.capabilities.maxStorageBuffers)
        require(bindings.count { it.sampled } <= context.capabilities.maxTextureUnits)
        MemoryStack.stackPush().use { stack ->
            val shader = compile(stack, source)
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

    private fun compile(stack: MemoryStack, source: String): Long {
        val compiler = Shaderc.shaderc_compiler_initialize()
        check(compiler != 0L)
        try {
            val result = Shaderc.shaderc_compile_into_spv(compiler, source, Shaderc.shaderc_glsl_compute_shader, "compute", "main", 0)
            check(result != 0L)
            try {
                require(Shaderc.shaderc_result_get_compilation_status(result) == Shaderc.shaderc_compilation_status_success) {
                    Shaderc.shaderc_result_get_error_message(result).orEmpty()
                }
                val info = VkShaderModuleCreateInfo.calloc(stack).`sType$Default`()
                    .pCode(checkNotNull(Shaderc.shaderc_result_get_bytes(result)))
                val module = stack.mallocLong(1)
                vkCheck(VK.vkCreateShaderModule(device.handle, info, null, module), "Create compute module")
                return module[0]
            } finally {
                Shaderc.shaderc_result_release(result)
            }
        } finally {
            Shaderc.shaderc_compiler_release(compiler)
        }
    }

    private fun descriptor(index: Int) = when {
        bindings[index].sampled -> VK.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER
        bindings[index].image -> VK.VK_DESCRIPTOR_TYPE_STORAGE_IMAGE
        else -> VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER
    }

    private fun createLayout(stack: MemoryStack) {
        val entries = VkDescriptorSetLayoutBinding.calloc(bindings.size, stack)
        for (i in bindings.indices) {
            entries[i].binding(i).descriptorCount(1).descriptorType(descriptor(i)).stageFlags(VK.VK_SHADER_STAGE_COMPUTE_BIT)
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
            val set = frame.descriptors.allocate(stack, descriptors)
            val writes = VkWriteDescriptorSet.calloc(bindings.size, stack)
            for (i in bindings.indices) {
                val write = writes[i].`sType$Default`().dstSet(set).dstBinding(i).descriptorType(descriptor(i)).descriptorCount(1)
                bind(stack, command, write, bindings[i], resources[i])
            }
            VK.vkUpdateDescriptorSets(device.handle, writes, null)
            dependency(stack, command, true)
            VK.vkCmdBindPipeline(command, VK.VK_PIPELINE_BIND_POINT_COMPUTE, pipeline)
            VK.vkCmdBindDescriptorSets(command, VK.VK_PIPELINE_BIND_POINT_COMPUTE, layout, 0, stack.longs(set), null)
            if (words > 0) {
                val values = stack.mallocInt(words).put(constants).flip()
                VK.vkCmdPushConstants(command, layout, VK.VK_SHADER_STAGE_COMPUTE_BIT, 0, values)
            }
            VK.vkCmdDispatch(command, groupsX, groupsY, groupsZ)
            dependency(stack, command, false)
            resources.forEachIndexed { index, resource ->
                if (bindings[index].access != StorageAccess.READ) publish(resource)
            }
        }
    }

    private fun bind(
        stack: MemoryStack,
        command: VkCommandBuffer,
        write: VkWriteDescriptorSet,
        binding: ComputeBinding,
        resource: ComputeResource
    ) {
        if (binding.sampled) {
            require(resource is SampledImage)
            val texture = resource.texture
            val sampler = resource.sampler
            require(texture is VkSampledTexture && texture.resourceGeneration == resourceGeneration)
            require(sampler is VkTextureSampler && sampler.resourceGeneration == resourceGeneration)
            require(!texture.depth || sampler.sampling == TextureSampling.NEAREST)
            sampler.checkOpen()
            val info = VkDescriptorImageInfo.calloc(1, stack)
                .imageView(texture.prepare().sampleView)
                .sampler(sampler.handle)
                .imageLayout(VK.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
            write.pImageInfo(info)
        } else if (binding.image) {
            require(resource is VkStorageImage && resource.resourceGeneration == resourceGeneration)
            require(resource.initialized || binding.access == StorageAccess.WRITE)
            val info = VkDescriptorImageInfo.calloc(1, stack)
                .imageView(resource.storage(command))
                .imageLayout(VK.VK_IMAGE_LAYOUT_GENERAL)
            write.pImageInfo(info)
        } else {
            require(resource is StorageBuffer)
            val (buffer, offset, size) = resource.range
            require(buffer is VkGraphicsBuffer && buffer.device === context.device)
            require(offset % limits.minStorageBufferOffsetAlignment() == 0L && size <= limits.maxStorageBufferRange().toUInt().toLong())
            if (binding.access != StorageAccess.WRITE) buffer.requireInitialized(offset, size)
            write.pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(buffer.useHandle()).offset(offset).range(size))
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
