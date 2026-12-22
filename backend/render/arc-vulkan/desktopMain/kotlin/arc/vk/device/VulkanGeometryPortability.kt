package arc.vk.device

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRPortabilitySubset.VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME
import org.lwjgl.vulkan.VK10.VK_POLYGON_MODE_POINT
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_FAN
import org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceFeatures2
import org.lwjgl.vulkan.VK11.vkGetPhysicalDeviceProperties2
import org.lwjgl.vulkan.VkDeviceCreateInfo
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures2
import org.lwjgl.vulkan.VkPhysicalDevicePortabilitySubsetFeaturesKHR
import org.lwjgl.vulkan.VkPhysicalDevicePortabilitySubsetPropertiesKHR
import org.lwjgl.vulkan.VkPhysicalDeviceProperties2

/** Physical-device restrictions that apply only when VK_KHR_portability_subset is present. */
internal data class VulkanGeometryPortability(
    val minVertexStrideAlignment: Int,
    val triangleFans: Boolean,
    val pointPolygons: Boolean
) {

    init {
        require(minVertexStrideAlignment > 0 && minVertexStrideAlignment.countOneBits() == 1) {
            "Invalid Vulkan vertex stride alignment $minVertexStrideAlignment"
        }
    }

    fun requireStride(binding: Int, stride: Int) {
        require(stride >= minVertexStrideAlignment && stride % minVertexStrideAlignment == 0) {
            "Vertex binding $binding has stride $stride; this Vulkan device requires a positive multiple of $minVertexStrideAlignment bytes"
        }
    }

    fun requireTopology(topology: Int) {
        require(triangleFans || topology != VK_PRIMITIVE_TOPOLOGY_TRIANGLE_FAN) {
            "This Vulkan device does not support triangle fans; use a triangle list"
        }
    }

    fun requirePolygonMode(mode: Int, discard: Boolean) {
        require(pointPolygons || discard || mode != VK_POLYGON_MODE_POINT) {
            "This Vulkan device does not support point polygon rasterization"
        }
    }

    fun enable(stack: MemoryStack, info: VkDeviceCreateInfo) {
        val features = VkPhysicalDevicePortabilitySubsetFeaturesKHR.calloc(stack).`sType$Default`()
            .triangleFans(triangleFans)
            .pointPolygons(pointPolygons)
        info.pNext(features)
    }

    companion object {

        fun inspect(stack: MemoryStack, device: VkPhysicalDevice, extensions: Set<String>): VulkanGeometryPortability? {
            if (VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME !in extensions) return null

            val properties = VkPhysicalDevicePortabilitySubsetPropertiesKHR.calloc(stack).`sType$Default`()
            vkGetPhysicalDeviceProperties2(device, VkPhysicalDeviceProperties2.calloc(stack).`sType$Default`().pNext(properties))
            val features = VkPhysicalDevicePortabilitySubsetFeaturesKHR.calloc(stack).`sType$Default`()
            vkGetPhysicalDeviceFeatures2(device, VkPhysicalDeviceFeatures2.calloc(stack).`sType$Default`().pNext(features))
            return VulkanGeometryPortability(properties.minVertexInputBindingStrideAlignment(), features.triangleFans(), features.pointPolygons())
        }
    }
}
