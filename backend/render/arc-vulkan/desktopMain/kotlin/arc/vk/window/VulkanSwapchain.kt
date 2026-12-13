package arc.vk.window

import arc.util.pattern.Cleanable
import arc.vk.device.VulkanDevice
import arc.vk.device.VulkanImage
import arc.vk.device.VulkanPhysicalDevice
import arc.vk.util.VkUtils.vkCheck
import arc.window.Window
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRSurface.VK_COLOR_SPACE_SRGB_NONLINEAR_KHR
import org.lwjgl.vulkan.KHRSurface.VK_PRESENT_MODE_FIFO_KHR
import org.lwjgl.vulkan.KHRSurface.VK_PRESENT_MODE_IMMEDIATE_KHR
import org.lwjgl.vulkan.KHRSurface.VK_PRESENT_MODE_MAILBOX_KHR
import org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceCapabilitiesKHR
import org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfacePresentModesKHR
import org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceSupportKHR
import org.lwjgl.vulkan.KHRSwapchain.VK_IMAGE_LAYOUT_PRESENT_SRC_KHR
import org.lwjgl.vulkan.KHRSwapchain.vkAcquireNextImageKHR
import org.lwjgl.vulkan.KHRSwapchain.vkCreateSwapchainKHR
import org.lwjgl.vulkan.KHRSwapchain.vkDestroySwapchainKHR
import org.lwjgl.vulkan.KHRSwapchain.vkGetSwapchainImagesKHR
import org.lwjgl.vulkan.KHRSwapchain.vkQueuePresentKHR
import org.lwjgl.vulkan.VK10.VK_FILTER_NEAREST
import org.lwjgl.vulkan.VK10.VK_IMAGE_ASPECT_COLOR_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_UNDEFINED
import org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE
import org.lwjgl.vulkan.VK10.VK_SHARING_MODE_CONCURRENT
import org.lwjgl.vulkan.VK10.VK_TRUE
import org.lwjgl.vulkan.VK10.vkCmdBlitImage
import org.lwjgl.vulkan.VK10.vkDestroySemaphore
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkImageBlit
import org.lwjgl.vulkan.VkPresentInfoKHR
import org.lwjgl.vulkan.VkSurfaceCapabilitiesKHR
import org.lwjgl.vulkan.VkSwapchainCreateInfoKHR

internal class VulkanSwapchain(
    private val device: VulkanDevice,
    window: Window,
    surface: Long,
    previous: Long
) : Cleanable {

    val width: Int
    val height: Int
    val vsync = window.isVsync
    val handle: Long

    private val images: LongArray
    private val finished: LongArray
    private var index = 0

    val ready: Long get() = finished[index]

    init {
        MemoryStack.stackPush().use { stack ->
            val physical = device.physical
            if (previous == VK_NULL_HANDLE) {
                val supported = stack.ints(0)
                vkCheck(vkGetPhysicalDeviceSurfaceSupportKHR(physical.handle, physical.present, surface, supported), "Get presentation support")
                check(supported[0] == VK_TRUE) { "The present queue does not support this surface" }
            }

            val caps = VkSurfaceCapabilitiesKHR.calloc(stack)
            vkCheck(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(physical.handle, surface, caps), "Get surface capabilities")

            width = extent(caps.currentExtent().width(), window.width, caps.minImageExtent().width(), caps.maxImageExtent().width())
            height = extent(caps.currentExtent().height(), window.height, caps.minImageExtent().height(), caps.maxImageExtent().height())
            val format = checkNotNull(VulkanPhysicalDevice.surfaceFormat(physical.handle, surface))
            val maximum = if (caps.maxImageCount() == 0) Int.MAX_VALUE else caps.maxImageCount()

            val info = VkSwapchainCreateInfoKHR.calloc(stack).`sType$Default`()
                .surface(surface)
                .minImageCount((caps.minImageCount() + 1).coerceAtMost(maximum))
                .imageFormat(format)
                .imageColorSpace(VK_COLOR_SPACE_SRGB_NONLINEAR_KHR)
                .imageArrayLayers(1)
                .imageUsage(VK_IMAGE_USAGE_TRANSFER_DST_BIT)
                .preTransform(caps.currentTransform())
                .compositeAlpha(Integer.lowestOneBit(caps.supportedCompositeAlpha()))
                .presentMode(presentMode(stack, surface))
                .clipped(true)
                .oldSwapchain(previous)
            info.imageExtent().set(width, height)
            if (physical.graphics != physical.present) {
                info.imageSharingMode(VK_SHARING_MODE_CONCURRENT)
                    .pQueueFamilyIndices(stack.ints(physical.graphics, physical.present))
            }

            val result = stack.mallocLong(1)
            vkCheck(vkCreateSwapchainKHR(device.handle, info, null, result), "Create swapchain")
            handle = result[0]

            val semaphores = mutableListOf<Long>()
            try {
                val count = stack.ints(0)
                vkCheck(vkGetSwapchainImagesKHR(device.handle, handle, count, null), "Count swapchain images")
                val buffers = stack.mallocLong(count[0])
                vkCheck(vkGetSwapchainImagesKHR(device.handle, handle, count, buffers), "Get swapchain images")
                images = LongArray(count[0]) { buffers[it] }

                // Reacquiring an image also makes its presentation semaphore reusable.
                repeat(images.size) { semaphores.add(device.createSemaphore()) }
                finished = semaphores.toLongArray()
            } catch (failure: Throwable) {
                semaphores.forEach { vkDestroySemaphore(device.handle, it, null) }
                vkDestroySwapchainKHR(device.handle, handle, null)
                throw failure
            }
        }
    }

    fun matches(window: Window): Boolean {
        return width == window.width && height == window.height && vsync == window.isVsync
    }

    private fun extent(current: Int, requested: Int, min: Int, max: Int): Int {
        return if (current == -1) requested.coerceIn(min, max) else current
    }

    private fun presentMode(stack: MemoryStack, surface: Long): Int {
        if (vsync) return VK_PRESENT_MODE_FIFO_KHR

        val physical = device.physical.handle
        val count = stack.ints(0)
        vkCheck(vkGetPhysicalDeviceSurfacePresentModesKHR(physical, surface, count, null), "Count present modes")
        val modes = stack.mallocInt(count[0])
        vkCheck(vkGetPhysicalDeviceSurfacePresentModesKHR(physical, surface, count, modes), "Get present modes")

        var fallback = VK_PRESENT_MODE_FIFO_KHR
        for (i in 0 until count[0]) {
            when (modes[i]) {
                VK_PRESENT_MODE_MAILBOX_KHR -> return VK_PRESENT_MODE_MAILBOX_KHR
                VK_PRESENT_MODE_IMMEDIATE_KHR -> fallback = VK_PRESENT_MODE_IMMEDIATE_KHR
            }
        }
        return fallback
    }

    fun acquire(semaphore: Long): Int {
        MemoryStack.stackPush().use { stack ->
            val next = stack.ints(0)
            val result = vkAcquireNextImageKHR(device.handle, handle, -1L, semaphore, VK_NULL_HANDLE, next)
            index = next[0]
            return result
        }
    }

    fun blit(command: VkCommandBuffer, source: VulkanImage) {
        source.transition(command, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL)
        val image = images[index]
        // The layout transition must wait at the same stage as the acquire semaphore.
        VulkanImage.barrier(
            command, image, VK_IMAGE_ASPECT_COLOR_BIT, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL
        )

        MemoryStack.stackPush().use { stack ->
            // Arc uses a lower-left origin for both drawing and sampling render targets.
            // Flip once at presentation, keeping the same orientation for all intermediate passes.
            val region = VkImageBlit.calloc(1, stack)
            region.srcSubresource().set(VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1)
            region.srcOffsets(1).set(width, height, 1)
            region.dstSubresource().set(VK_IMAGE_ASPECT_COLOR_BIT, 0, 0, 1)
            region.dstOffsets(0).set(0, height, 0)
            region.dstOffsets(1).set(width, 0, 1)

            vkCmdBlitImage(
                command, source.handle, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL,
                image, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, region, VK_FILTER_NEAREST
            )
        }

        VulkanImage.barrier(command, image, VK_IMAGE_ASPECT_COLOR_BIT, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, VK_IMAGE_LAYOUT_PRESENT_SRC_KHR)
    }

    fun present(): Int {
        MemoryStack.stackPush().use { stack ->
            val info = VkPresentInfoKHR.calloc(stack).`sType$Default`()
                .pWaitSemaphores(stack.longs(ready))
                .swapchainCount(1)
                .pSwapchains(stack.longs(handle))
                .pImageIndices(stack.ints(index))
            return vkQueuePresentKHR(device.present, info)
        }
    }

    override fun cleanup() {
        finished.forEach { vkDestroySemaphore(device.handle, it, null) }
        vkDestroySwapchainKHR(device.handle, handle, null)
    }
}
