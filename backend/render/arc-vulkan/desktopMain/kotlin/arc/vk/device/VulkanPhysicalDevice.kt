package arc.vk.device

import arc.vk.VulkanInstance
import arc.vk.VulkanUnavailableException
import arc.vk.util.VkUtils.asLimit
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRPortabilitySubset
import org.lwjgl.vulkan.KHRSurface
import org.lwjgl.vulkan.KHRSwapchain
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VK11
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkExtensionProperties
import org.lwjgl.vulkan.VkFormatProperties
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures2
import org.lwjgl.vulkan.VkPhysicalDeviceProperties
import org.lwjgl.vulkan.VkPhysicalDeviceVulkan12Features
import org.lwjgl.vulkan.VkQueueFamilyProperties
import org.lwjgl.vulkan.VkSurfaceCapabilitiesKHR
import org.lwjgl.vulkan.VkSurfaceFormatKHR

@Suppress("LongParameterList") // Selection captures the capabilities of one physical device.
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

    private val properties = VkPhysicalDeviceProperties.create().also { VK10.vkGetPhysicalDeviceProperties(handle, it) }
    val features = VkPhysicalDeviceFeatures.create().also { VK10.vkGetPhysicalDeviceFeatures(handle, it) }
    val limits = properties.limits()
    val maxTextureUnits = minOf(
        limits.maxPerStageDescriptorSamplers().asLimit(), limits.maxPerStageDescriptorSampledImages().asLimit(),
        limits.maxDescriptorSetSamplers().asLimit(), limits.maxDescriptorSetSampledImages().asLimit()
    )

    val deviceName: String get() = properties.deviceNameString()

    val version: String
        get() {
            val version = properties.apiVersion()
            return "${VK10.VK_VERSION_MAJOR(version)}.${VK10.VK_VERSION_MINOR(version)}.${VK10.VK_VERSION_PATCH(version)}"
        }

    private val score: Int
        get() {
            val type = when (properties.deviceType()) {
                VK10.VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU -> 4
                VK10.VK_PHYSICAL_DEVICE_TYPE_INTEGRATED_GPU -> 3
                VK10.VK_PHYSICAL_DEVICE_TYPE_VIRTUAL_GPU -> 2
                else -> 1
            }
            return rays.score * 16 + type * 2 + if (graphics == present) 1 else 0
        }

    companion object {

        fun select(instance: VulkanInstance, surface: Long): VulkanPhysicalDevice {
            MemoryStack.stackPush().use { stack ->
                val count = stack.ints(0)
                vkCheck(VK10.vkEnumeratePhysicalDevices(instance.vkInstance, count, null), "Count physical devices")
                if (count[0] == 0) throw VulkanUnavailableException("No Vulkan devices found")

                val devices = stack.mallocPointer(count[0])
                vkCheck(VK10.vkEnumeratePhysicalDevices(instance.vkInstance, count, devices), "Get physical devices")
                return (0 until count[0]).mapNotNull {
                    inspect(VkPhysicalDevice(devices[it], instance.vkInstance), surface, instance.version)
                }.maxByOrNull { it.score }
                    ?: throw VulkanUnavailableException("No Vulkan 1.1 device supports drawing and presenting to this window")
            }
        }

        private fun inspect(device: VkPhysicalDevice, surface: Long, version: Int): VulkanPhysicalDevice? {
            MemoryStack.stackPush().use { stack ->
                val properties = VkPhysicalDeviceProperties.calloc(stack)
                VK10.vkGetPhysicalDeviceProperties(device, properties)
                if (properties.apiVersion() < VK11.VK_API_VERSION_1_1) return null

                val count = stack.ints(0)
                vkCheck(VK10.vkEnumerateDeviceExtensionProperties(device, null as String?, count, null), "Count device extensions")
                // Extension lists can exceed the default size of the thread's memory stack.
                val extensions = VkExtensionProperties.create(count[0])
                vkCheck(VK10.vkEnumerateDeviceExtensionProperties(device, null as String?, count, extensions), "Get device extensions")
                if (extensions.none { it.extensionNameString() == KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME }) return null

                VK10.vkGetPhysicalDeviceQueueFamilyProperties(device, count, null)
                val families = VkQueueFamilyProperties.calloc(count[0], stack)
                VK10.vkGetPhysicalDeviceQueueFamilyProperties(device, count, families)
                val graphics = (0 until count[0]).filter { families[it].queueFlags() and VK10.VK_QUEUE_GRAPHICS_BIT != 0 }
                val present = (0 until count[0]).filter {
                    val supported = stack.ints(0)
                    vkCheck(KHRSurface.vkGetPhysicalDeviceSurfaceSupportKHR(device, it, surface, supported), "Get presentation support")
                    supported[0] == VK10.VK_TRUE
                }
                val shared = graphics.firstOrNull { it in present }
                val drawQueue = shared ?: graphics.firstOrNull() ?: return null
                val presentQueue = shared ?: present.firstOrNull() ?: return null

                val caps = VkSurfaceCapabilitiesKHR.calloc(stack)
                vkCheck(KHRSurface.vkGetPhysicalDeviceSurfaceCapabilitiesKHR(device, surface, caps), "Get surface capabilities")
                if (caps.supportedUsageFlags() and VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT == 0) return null
                if (surfaceFormat(device, surface) == null) return null

                val format = VkFormatProperties.calloc(stack)
                VK10.vkGetPhysicalDeviceFormatProperties(device, VK10.VK_FORMAT_R8G8B8A8_UNORM, format)
                if (format.optimalTilingFeatures() and VK10.VK_FORMAT_FEATURE_BLIT_SRC_BIT == 0) return null

                val compute = families[drawQueue].queueFlags() and org.lwjgl.vulkan.VK10.VK_QUEUE_COMPUTE_BIT != 0
                val storage = compute && format.optimalTilingFeatures() and org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_STORAGE_IMAGE_BIT != 0
                VK10.vkGetPhysicalDeviceFormatProperties(device, VK10.VK_FORMAT_R16G16B16A16_SFLOAT, format)
                val hdrFeatures = VK10.VK_FORMAT_FEATURE_COLOR_ATTACHMENT_BIT or VK10.VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT or
                        VK10.VK_FORMAT_FEATURE_SAMPLED_IMAGE_FILTER_LINEAR_BIT
                val hdr = format.optimalTilingFeatures() and hdrFeatures == hdrFeatures
                val depthFeatures = VK10.VK_FORMAT_FEATURE_DEPTH_STENCIL_ATTACHMENT_BIT or VK10.VK_FORMAT_FEATURE_SAMPLED_IMAGE_BIT
                val depth = intArrayOf(VK10.VK_FORMAT_D24_UNORM_S8_UINT, VK10.VK_FORMAT_D32_SFLOAT_S8_UINT).firstOrNull {
                    VK10.vkGetPhysicalDeviceFormatProperties(device, it, format)
                    format.optimalTilingFeatures() and depthFeatures == depthFeatures
                } ?: return null

                val portability = extensions.any { it.extensionNameString() == KHRPortabilitySubset.VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME }
                val api = minOf(version, properties.apiVersion())
                val indirectCount = if (api >= VK.VK_API_VERSION_1_2) {
                    val features = VkPhysicalDeviceVulkan12Features.calloc(stack).`sType$Default`()
                    VK.vkGetPhysicalDeviceFeatures2(device, VkPhysicalDeviceFeatures2.calloc(stack).`sType$Default`().pNext(features))
                    features.drawIndirectCount()
                } else false
                val profile = Profile(compute, storage, hdr, vulkanSampleCount(stack, device, api, depth), indirectCount, portability)
                val names = extensions.map { it.extensionNameString() }.toSet()
                val rays = VulkanRayFeatures.inspect(device, api, profile, names)
                val stages = device.inspectStages(api, families[drawQueue].queueCount(), compute, names)
                val bits = families[drawQueue].timestampValidBits()
                return VulkanPhysicalDevice(device, drawQueue, presentQueue, depth, profile, bits, stages, rays)
            }
        }

        fun surfaceFormat(device: VkPhysicalDevice, surface: Long): Int? {
            MemoryStack.stackPush().use { stack ->
                val count = stack.ints(0)
                vkCheck(KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR(device, surface, count, null), "Count surface formats")
                if (count[0] == 0) return null

                val formats = VkSurfaceFormatKHR.calloc(count[0], stack)
                vkCheck(KHRSurface.vkGetPhysicalDeviceSurfaceFormatsKHR(device, surface, count, formats), "Get surface formats")
                val properties = VkFormatProperties.calloc(stack)
                return intArrayOf(
                    VK10.VK_FORMAT_R8G8B8A8_UNORM, VK10.VK_FORMAT_B8G8R8A8_UNORM,
                    VK10.VK_FORMAT_R8G8B8A8_SRGB, VK10.VK_FORMAT_B8G8R8A8_SRGB
                ).firstOrNull { candidate ->
                    VK10.vkGetPhysicalDeviceFormatProperties(device, candidate, properties)
                    properties.optimalTilingFeatures() and VK10.VK_FORMAT_FEATURE_BLIT_DST_BIT != 0 && formats.any {
                        (it.format() == candidate || it.format() == VK10.VK_FORMAT_UNDEFINED) &&
                                it.colorSpace() == KHRSurface.VK_COLOR_SPACE_SRGB_NONLINEAR_KHR
                    }
                }
            }
        }
    }
}
