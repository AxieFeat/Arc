package arc.vk.device

import arc.vk.VulkanInstance
import arc.vk.VulkanUnavailableException
import arc.vk.util.VkUtils.asLimit
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRPortabilitySubset.VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME
import org.lwjgl.vulkan.KHRSurface.VK_COLOR_SPACE_SRGB_NONLINEAR_KHR
import org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceCapabilitiesKHR
import org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR
import org.lwjgl.vulkan.KHRSurface.vkGetPhysicalDeviceSurfaceSupportKHR
import org.lwjgl.vulkan.KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME
import org.lwjgl.vulkan.VK10.VK_FORMAT_B8G8R8A8_SRGB
import org.lwjgl.vulkan.VK10.VK_FORMAT_B8G8R8A8_UNORM
import org.lwjgl.vulkan.VK10.VK_FORMAT_D24_UNORM_S8_UINT
import org.lwjgl.vulkan.VK10.VK_FORMAT_D32_SFLOAT_S8_UINT
import org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_BLIT_DST_BIT
import org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_BLIT_SRC_BIT
import org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8A8_SRGB
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8A8_UNORM
import org.lwjgl.vulkan.VK10.VK_FORMAT_UNDEFINED
import org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT
import org.lwjgl.vulkan.VK10.VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU
import org.lwjgl.vulkan.VK10.VK_PHYSICAL_DEVICE_TYPE_INTEGRATED_GPU
import org.lwjgl.vulkan.VK10.VK_PHYSICAL_DEVICE_TYPE_VIRTUAL_GPU
import org.lwjgl.vulkan.VK10.VK_QUEUE_GRAPHICS_BIT
import org.lwjgl.vulkan.VK10.VK_TRUE
import org.lwjgl.vulkan.VK10.VK_VERSION_MAJOR
import org.lwjgl.vulkan.VK10.VK_VERSION_MINOR
import org.lwjgl.vulkan.VK10.VK_VERSION_PATCH
import org.lwjgl.vulkan.VK10.vkEnumerateDeviceExtensionProperties
import org.lwjgl.vulkan.VK10.vkEnumeratePhysicalDevices
import org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceFeatures
import org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceFormatProperties
import org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceProperties
import org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceQueueFamilyProperties
import org.lwjgl.vulkan.VK11.VK_API_VERSION_1_1
import org.lwjgl.vulkan.VkExtensionProperties
import org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT
import org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT
import org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R16G16B16A16_SFLOAT
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkPhysicalDeviceDepthStencilResolveProperties
import org.lwjgl.vulkan.VkPhysicalDeviceProperties2
import org.lwjgl.vulkan.VkImageFormatProperties
import org.lwjgl.vulkan.VkFormatProperties
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures2
import org.lwjgl.vulkan.VkPhysicalDeviceVulkan12Features
import org.lwjgl.vulkan.VkPhysicalDeviceProperties
import org.lwjgl.vulkan.VkQueueFamilyProperties
import org.lwjgl.vulkan.VkSurfaceCapabilitiesKHR
import org.lwjgl.vulkan.VkSurfaceFormatKHR

@Suppress("LongParameterList")
internal class VulkanPhysicalDevice private constructor(
    val handle: VkPhysicalDevice,
    val graphics: Int,
    val present: Int,
    val depthFormat: Int,
    val profile: Profile,
    val timestampBits: Int,
    val stages: arc.graphics.StageCapabilities,
    val rays: VulkanRayFeatures
) {

    data class Profile(
        val compute: Boolean,
        val storageImages: Boolean,
        val hdr: Boolean,
        val samples: Int,
        val indirectCount: Boolean,
        val portability: Boolean
    )

    private val properties = VkPhysicalDeviceProperties.create().also { vkGetPhysicalDeviceProperties(handle, it) }
    val features = VkPhysicalDeviceFeatures.create().also { vkGetPhysicalDeviceFeatures(handle, it) }
    val limits = properties.limits()
    val maxTextureUnits = minOf(
        limits.maxPerStageDescriptorSamplers().asLimit(), limits.maxPerStageDescriptorSampledImages().asLimit(),
        limits.maxDescriptorSetSamplers().asLimit(), limits.maxDescriptorSetSampledImages().asLimit()
    )

    val deviceName: String get() = properties.deviceNameString()

    val version: String
        get() {
            val version = properties.apiVersion()
            return "${VK_VERSION_MAJOR(version)}.${VK_VERSION_MINOR(version)}.${VK_VERSION_PATCH(version)}"
        }

    private val score: Int
        get() {
            val type = when (properties.deviceType()) {
                VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU -> 4
                VK_PHYSICAL_DEVICE_TYPE_INTEGRATED_GPU -> 3
                VK_PHYSICAL_DEVICE_TYPE_VIRTUAL_GPU -> 2
                else -> 1
            }
            return rays.score * 16 + type * 2 + if (graphics == present) 1 else 0
        }

    companion object {

        fun select(instance: VulkanInstance, surface: Long): VulkanPhysicalDevice {
            MemoryStack.stackPush().use { stack ->
                val count = stack.ints(0)
                vkCheck(vkEnumeratePhysicalDevices(instance.vkInstance, count, null), "Count physical devices")
                if (count[0] == 0) throw VulkanUnavailableException("No Vulkan devices found")

                val devices = stack.mallocPointer(count[0])
                vkCheck(vkEnumeratePhysicalDevices(instance.vkInstance, count, devices), "Get physical devices")
                return (0 until count[0]).mapNotNull {
                    inspect(VkPhysicalDevice(devices[it], instance.vkInstance), surface, instance.version)
                }.maxByOrNull { it.score }
                    ?: throw VulkanUnavailableException("No Vulkan 1.1 device supports drawing and presenting to this window")
            }
        }

        private fun inspect(device: VkPhysicalDevice, surface: Long, version: Int): VulkanPhysicalDevice? {
            MemoryStack.stackPush().use { stack ->
                val properties = VkPhysicalDeviceProperties.calloc(stack)
                vkGetPhysicalDeviceProperties(device, properties)
                if (properties.apiVersion() < VK_API_VERSION_1_1) return null

                val count = stack.ints(0)
                vkCheck(vkEnumerateDeviceExtensionProperties(device, null as String?, count, null), "Count device extensions")
                // Extension lists can exceed the default size of the thread's memory stack.
                val extensions = VkExtensionProperties.create(count[0])
                vkCheck(vkEnumerateDeviceExtensionProperties(device, null as String?, count, extensions), "Get device extensions")
                if (extensions.none { it.extensionNameString() == VK_KHR_SWAPCHAIN_EXTENSION_NAME }) return null

                vkGetPhysicalDeviceQueueFamilyProperties(device, count, null)
                val families = VkQueueFamilyProperties.calloc(count[0], stack)
                vkGetPhysicalDeviceQueueFamilyProperties(device, count, families)
                val graphics = (0 until count[0]).filter { families[it].queueFlags() and VK_QUEUE_GRAPHICS_BIT != 0 }
                val present = (0 until count[0]).filter {
                    val supported = stack.ints(0)
                    vkCheck(vkGetPhysicalDeviceSurfaceSupportKHR(device, it, surface, supported), "Get presentation support")
                    supported[0] == VK_TRUE
                }
                val shared = graphics.firstOrNull { it in present }
                val drawQueue = shared ?: graphics.firstOrNull() ?: return null
                val presentQueue = shared ?: present.firstOrNull() ?: return null

                val caps = VkSurfaceCapabilitiesKHR.calloc(stack)
                vkCheck(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(device, surface, caps), "Get surface capabilities")
                if (caps.supportedUsageFlags() and VK_IMAGE_USAGE_TRANSFER_DST_BIT == 0) return null
                if (surfaceFormat(device, surface) == null) return null

                val format = VkFormatProperties.calloc(stack)
                vkGetPhysicalDeviceFormatProperties(device, VK_FORMAT_R8G8B8A8_UNORM, format)
                if (format.optimalTilingFeatures() and VK_FORMAT_FEATURE_BLIT_SRC_BIT == 0) return null

                val compute = families[drawQueue].queueFlags() and org.lwjgl.vulkan.VK10.VK_QUEUE_COMPUTE_BIT != 0
                val storage = compute && format.optimalTilingFeatures() and org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT != 0
                vkGetPhysicalDeviceFormatProperties(device, VK_FORMAT_R16G16B16A16_SFLOAT, format)
                val hdrFeatures = VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT or VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT or
                        VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT
                val hdr = format.optimalTilingFeatures() and hdrFeatures == hdrFeatures
                val depthFeatures = VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT or VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT
                val depth = intArrayOf(VK_FORMAT_D24_UNORM_S8_UINT, VK_FORMAT_D32_SFLOAT_S8_UINT).firstOrNull {
                    vkGetPhysicalDeviceFormatProperties(device, it, format)
                    format.optimalTilingFeatures() and depthFeatures == depthFeatures
                } ?: return null

                val portability = extensions.any { it.extensionNameString() == VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME }
                val api = minOf(version, properties.apiVersion())
                val indirectCount = if (api >= VK.VK_API_VERSION_1_2) {
                    val features = VkPhysicalDeviceVulkan12Features.calloc(stack).`sType$Default`()
                    VK.vkGetPhysicalDeviceFeatures2(device, VkPhysicalDeviceFeatures2.calloc(stack).`sType$Default`().pNext(features))
                    features.drawIndirectCount()
                } else false
                val profile = Profile(compute, storage, hdr, sampleCount(stack, device, api, depth), indirectCount, portability)
                val names = extensions.map { it.extensionNameString() }.toSet()
                val rays = VulkanRayFeatures.inspect(device, api, profile, names)
                val stages = device.inspectStages(api, families[drawQueue].queueCount(), compute, names)
                val bits = families[drawQueue].timestampValidBits()
                return VulkanPhysicalDevice(device, drawQueue, presentQueue, depth, profile, bits, stages, rays)
            }
        }

        private fun sampleCount(stack: MemoryStack, device: VkPhysicalDevice, version: Int, depth: Int): Int {
            if (version < VK.VK_API_VERSION_1_2) return 1
            val resolve = VkPhysicalDeviceDepthStencilResolveProperties.calloc(stack).`sType$Default`()
            val properties = VkPhysicalDeviceProperties2.calloc(stack).`sType$Default`().pNext(resolve)
            VK.vkGetPhysicalDeviceProperties2(device, properties)
            val modes = resolve.supportedDepthResolveModes() and resolve.supportedStencilResolveModes()
            if (modes and VK.VK_RESOLVE_MODE_SAMPLE_ZERO_BIT == 0) return 1

            val image = VkImageFormatProperties.calloc(stack)
            fun counts(format: Int, usage: Int): Int {
                val status = VK.vkGetPhysicalDeviceImageFormatProperties(
                    device, format, VK.VK_IMAGE_TYPE_2D, VK.VK_IMAGE_TILING_OPTIMAL, usage, 0, image
                )
                return if (status == VK.VK_SUCCESS) image.sampleCounts() else 1
            }

            val flags = counts(VK_FORMAT_R8G8B8A8_UNORM, VK.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT) and
                    counts(depth, VK.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT)
            // Advertise a contiguous range of sample counts for the portable profile.
            if (flags and VK.VK_SAMPLE_COUNT_2_BIT == 0) return 1
            return if (flags and VK.VK_SAMPLE_COUNT_4_BIT != 0) VK.VK_SAMPLE_COUNT_4_BIT else VK.VK_SAMPLE_COUNT_2_BIT
        }

        fun surfaceFormat(device: VkPhysicalDevice, surface: Long): Int? {
            MemoryStack.stackPush().use { stack ->
                val count = stack.ints(0)
                vkCheck(vkGetPhysicalDeviceSurfaceFormatsKHR(device, surface, count, null), "Count surface formats")
                if (count[0] == 0) return null

                val formats = VkSurfaceFormatKHR.calloc(count[0], stack)
                vkCheck(vkGetPhysicalDeviceSurfaceFormatsKHR(device, surface, count, formats), "Get surface formats")
                val properties = VkFormatProperties.calloc(stack)
                return intArrayOf(
                    VK_FORMAT_R8G8B8A8_UNORM, VK_FORMAT_B8G8R8A8_UNORM,
                    VK_FORMAT_R8G8B8A8_SRGB, VK_FORMAT_B8G8R8A8_SRGB
                ).firstOrNull { candidate ->
                    vkGetPhysicalDeviceFormatProperties(device, candidate, properties)
                    properties.optimalTilingFeatures() and VK_FORMAT_FEATURE_BLIT_DST_BIT != 0 && formats.any {
                        (it.format() == candidate || it.format() == VK_FORMAT_UNDEFINED) &&
                                it.colorSpace() == VK_COLOR_SPACE_SRGB_NONLINEAR_KHR
                    }
                }
            }
        }
    }
}
