package arc.vk.graphics

import arc.graphics.ComputeBinding
import arc.vk.shader.FrameDescriptorCache
import arc.vk.shader.VulkanDescriptors
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10 as VK
import org.lwjgl.vulkan.VkDescriptorBufferInfo
import org.lwjgl.vulkan.VkDescriptorImageInfo
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkWriteDescriptorSet

/** Resolving live resources updates only the lookup key. Native writes are needed only for a new immutable set. */
internal class VulkanComputeBindings(private val device: VkDevice, bindings: List<ComputeBinding>) {

    private val types = IntArray(bindings.size) { index ->
        val binding = bindings[index]
        when {
            binding.sampled -> VK.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER
            binding.image -> VK.VK_DESCRIPTOR_TYPE_STORAGE_IMAGE
            else -> VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER
        }
    }
    private val key = FrameDescriptorCache.Key(bindings.size, FIELDS)

    fun type(index: Int) = types[index]

    fun buffer(index: Int, handle: Long, offset: Long, range: Long) {
        record(index, handle, offset, range)
    }

    fun image(index: Int, view: Long, sampler: Long, layout: Int) {
        record(index, view, sampler, layout.toLong())
    }

    private fun record(index: Int, handle: Long, second: Long, third: Long) {
        val start = 1 + index * FIELDS
        key.data[start] = handle
        key.data[start + 1] = second
        key.data[start + 2] = third
    }

    fun acquire(stack: MemoryStack, frame: VulkanDescriptors, layout: Long): Long {
        key.data[0] = layout
        return frame.cachedSet(stack, key) { write(stack, it) }
    }

    private fun write(stack: MemoryStack, set: Long) {
        val writes = VkWriteDescriptorSet.calloc(types.size, stack)
        val data = key.data
        for (index in types.indices) {
            val start = 1 + index * FIELDS
            val type = types[index]
            val write = writes[index].`sType$Default`().dstSet(set).dstBinding(index).descriptorType(type).descriptorCount(1)
            if (type == VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER) {
                write.pBufferInfo(VkDescriptorBufferInfo.calloc(1, stack).buffer(data[start]).offset(data[start + 1]).range(data[start + 2]))
            } else {
                val info = VkDescriptorImageInfo.calloc(1, stack)
                    .imageView(data[start])
                    .sampler(data[start + 1])
                    .imageLayout(data[start + 2].toInt())
                write.pImageInfo(info)
            }
        }
        VK.vkUpdateDescriptorSets(device, writes, null)
    }

    private companion object {

        const val FIELDS = 3
    }
}
