package arc.vk.graphics

import arc.vk.device.VulkanBuffer
import arc.vk.texture.VkTexture
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkDescriptorBufferInfo
import org.lwjgl.vulkan.VkDescriptorImageInfo
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo
import org.lwjgl.vulkan.VkDescriptorPoolSize
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo
import org.lwjgl.vulkan.VkPushConstantRange
import org.lwjgl.vulkan.VkWriteDescriptorSet

@Suppress("MagicNumber") // Binding numbers are shared with the procedural shader interface.
internal class VkSurfaceBindings(
    private val device: VkDevice,
    private val images: List<VkTexture>,
    private val buffers: List<VulkanBuffer>,
    private val outputs: List<VulkanBuffer>,
    private val parameterWords: Int
) {

    private var descriptors = 0L
    private var pool = 0L

    var layout = 0L
        private set
    val sets = LongArray(if (parameterWords == 0) 1 else VkRenderContext.FRAMES_IN_FLIGHT)

    fun create(stack: MemoryStack) {
        createLayout(stack)
        createBindings(stack)
    }

    private fun createLayout(stack: MemoryStack) {
        val bindings = VkDescriptorSetLayoutBinding.calloc(if (images.isEmpty()) 2 else 3, stack)
        bindings[0].binding(0).descriptorType(VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(1)
            .stageFlags(VK.VK_SHADER_STAGE_COMPUTE_BIT or VK.VK_SHADER_STAGE_FRAGMENT_BIT)
        bindings[1].binding(1).descriptorType(VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(buffers.size)
            .stageFlags(VK.VK_SHADER_STAGE_FRAGMENT_BIT)
        if (images.isNotEmpty()) {
            bindings[2].binding(2).descriptorType(VK.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(images.size)
                .stageFlags(VK.VK_SHADER_STAGE_FRAGMENT_BIT)
        }
        val info = VkDescriptorSetLayoutCreateInfo.calloc(stack).`sType$Default`().pBindings(bindings)
        val result = stack.mallocLong(1)
        vkCheck(VK.vkCreateDescriptorSetLayout(device, info, null, result), "Create surface bindings")
        descriptors = result[0]
        val create = VkPipelineLayoutCreateInfo.calloc(stack).`sType$Default`().pSetLayouts(stack.longs(descriptors))
        if (parameterWords > 0) {
            val range = VkPushConstantRange.calloc(1, stack).stageFlags(VK.VK_SHADER_STAGE_COMPUTE_BIT).size(parameterWords * 4)
            create.pPushConstantRanges(range)
        }
        vkCheck(VK.vkCreatePipelineLayout(device, create, null, result), "Create surface layout")
        layout = result[0]
    }

    // The table is immutable. A frame pool would rewrite every descriptor for every draw.
    private fun createBindings(stack: MemoryStack) {
        val sizes = VkDescriptorPoolSize.calloc(if (images.isEmpty()) 1 else 2, stack)
        sizes[0].set(VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, (buffers.size + 1) * sets.size)
        if (images.isNotEmpty()) sizes[1].set(VK.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, images.size * sets.size)
        val create = VkDescriptorPoolCreateInfo.calloc(stack).`sType$Default`().maxSets(sets.size).pPoolSizes(sizes)
        val result = stack.mallocLong(1)
        vkCheck(VK.vkCreateDescriptorPool(device, create, null, result), "Create surface descriptor pool")
        pool = result[0]
        val allocate = VkDescriptorSetAllocateInfo.calloc(stack).`sType$Default`()
            .descriptorPool(pool)
            .pSetLayouts(stack.longs(descriptors))
        for (index in sets.indices) {
            vkCheck(VK.vkAllocateDescriptorSets(device, allocate, result), "Allocate surface descriptors")
            sets[index] = result[0]
            writeBindings(stack, sets[index], outputs[index])
        }
    }

    private fun writeBindings(stack: MemoryStack, set: Long, output: VulkanBuffer) {
        VkDescriptorBufferInfo.calloc(buffers.size + 1).use { info ->
            info[0].buffer(output.handle).range(output.size.toLong())
            buffers.forEachIndexed { index, buffer ->
                info[index + 1].buffer(buffer.handle).range(buffer.size.toLong())
            }
            val writes = VkWriteDescriptorSet.calloc(2, stack)
            for (binding in 0..1) {
                val count = if (binding == 0) 1 else buffers.size
                writes[binding].`sType$Default`().dstSet(set).dstBinding(binding).descriptorCount(count)
                    .descriptorType(VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
                    .pBufferInfo(info.slice(binding, count))
            }
            VK.vkUpdateDescriptorSets(device, writes, null)
        }
    }

    fun uploadImages(stack: MemoryStack, set: Long, sampler: VkTextureSampler?) {
        val filter = checkNotNull(sampler)
        VkDescriptorImageInfo.calloc(images.size).use { info ->
            images.forEachIndexed { index, image ->
                info[index].sampler(filter.handle).imageView(image.prepare().view)
                    .imageLayout(VK.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
            }
            val write = VkWriteDescriptorSet.calloc(1, stack).`sType$Default`().dstSet(set).dstBinding(2)
                .descriptorCount(images.size)
                .descriptorType(VK.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                .pImageInfo(info)
            VK.vkUpdateDescriptorSets(device, write, null)
        }
    }

    fun destroy() {
        VK.vkDestroyPipelineLayout(device, layout, null)
        VK.vkDestroyDescriptorPool(device, pool, null)
        VK.vkDestroyDescriptorSetLayout(device, descriptors, null)
    }
}
