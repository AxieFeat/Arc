package arc.vk.graphics

import arc.vk.device.VulkanBuffer
import arc.vk.device.VulkanImage
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkMemoryBarrier

// Make transfer writes visible to the host before invalidating mapped memory.
internal fun VulkanImage.copyToHost(stack: MemoryStack, copy: VkCommandBuffer, buffer: VulkanBuffer) {
    transition(copy, VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL)
    VK10.vkCmdCopyImageToBuffer(copy, handle, VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, buffer.handle, copyRegion(stack))
    val barrier = VkMemoryBarrier.calloc(1, stack).`sType$Default`()
        .srcAccessMask(VK10.VK_ACCESS_TRANSFER_WRITE_BIT)
        .dstAccessMask(VK10.VK_ACCESS_HOST_READ_BIT)
    VK10.vkCmdPipelineBarrier(copy, VK10.VK_PIPELINE_STAGE_TRANSFER_BIT, VK10.VK_PIPELINE_STAGE_HOST_BIT, 0, barrier, null, null)
}
