package arc.vk.graphics

import arc.vk.device.VulkanDevice
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo

internal fun VulkanDevice.allocateCommand(stack: MemoryStack, pool: Long): VkCommandBuffer {
    val info = VkCommandBufferAllocateInfo.calloc(stack).`sType$Default`()
        .commandPool(pool)
        .level(VK10.VK_COMMAND_BUFFER_LEVEL_PRIMARY)
        .commandBufferCount(1)
    val pointer = stack.mallocPointer(1)
    vkCheck(VK10.vkAllocateCommandBuffers(handle, info, pointer), "Allocate command buffer")
    return VkCommandBuffer(pointer[0], handle)
}
