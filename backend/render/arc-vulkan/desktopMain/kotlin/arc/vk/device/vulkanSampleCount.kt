package arc.vk.device

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkImageFormatProperties
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceDepthStencilResolveProperties
import org.lwjgl.vulkan.VkPhysicalDeviceProperties2

internal fun vulkanSampleCount(stack: MemoryStack, device: VkPhysicalDevice, version: Int, depth: Int): Int {
    if (version < VK.VK_API_VERSION_1_2) return 1
    val resolve = VkPhysicalDeviceDepthStencilResolveProperties.calloc(stack).`sType$Default`()
    val properties = VkPhysicalDeviceProperties2.calloc(stack).`sType$Default`().pNext(resolve)
    VK.vkGetPhysicalDeviceProperties2(device, properties)
    val modes = resolve.supportedDepthResolveModes() and resolve.supportedStencilResolveModes()
    if (modes and VK.VK_RESOLVE_MODE_SAMPLE_ZERO_BIT == 0) return 1

    val image = VkImageFormatProperties.calloc(stack)

    val flags = counts(device, image, VK10.VK_FORMAT_R8G8B8A8_UNORM, VK.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT) and
            counts(device, image, depth, VK.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT)
    // Advertise a contiguous range of sample counts for the portable profile.
    if (flags and VK.VK_SAMPLE_COUNT_2_BIT == 0) return 1
    return if (flags and VK.VK_SAMPLE_COUNT_4_BIT != 0) VK.VK_SAMPLE_COUNT_4_BIT else VK.VK_SAMPLE_COUNT_2_BIT
}

private fun counts(device: VkPhysicalDevice, image: VkImageFormatProperties, format: Int, usage: Int): Int {
    val status = VK.vkGetPhysicalDeviceImageFormatProperties(
        device, format, VK.VK_IMAGE_TYPE_2D, VK.VK_IMAGE_TILING_OPTIMAL, usage, 0, image
    )
    return if (status == VK.VK_SUCCESS) image.sampleCounts() else 1
}
