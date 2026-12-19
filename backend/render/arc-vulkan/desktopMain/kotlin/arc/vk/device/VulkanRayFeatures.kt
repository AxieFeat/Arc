package arc.vk.device

import arc.ArcRuntime
import arc.graphics.FeaturePolicy
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRAccelerationStructure.VK_FORMAT_FEATURE_ACCELERATION_STRUCTURE_VERTEX_BUFFER_BIT_KHR
import org.lwjgl.vulkan.KHRAccelerationStructure.VK_KHR_ACCELERATION_STRUCTURE_EXTENSION_NAME
import org.lwjgl.vulkan.KHRDeferredHostOperations.VK_KHR_DEFERRED_HOST_OPERATIONS_EXTENSION_NAME
import org.lwjgl.vulkan.KHRRayQuery.VK_KHR_RAY_QUERY_EXTENSION_NAME
import org.lwjgl.vulkan.KHRRayTracingPipeline.VK_KHR_RAY_TRACING_PIPELINE_EXTENSION_NAME
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkDeviceCreateInfo
import org.lwjgl.vulkan.VkFormatProperties
import org.lwjgl.vulkan.VkPhysicalDevice
import org.lwjgl.vulkan.VkPhysicalDeviceAccelerationStructureFeaturesKHR
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures2
import org.lwjgl.vulkan.VkPhysicalDeviceRayQueryFeaturesKHR
import org.lwjgl.vulkan.VkPhysicalDeviceRayTracingPipelineFeaturesKHR
import org.lwjgl.vulkan.VkPhysicalDeviceVulkan12Features

internal class VulkanRayFeatures(val query: Boolean, val pipeline: Boolean) {

    val enabled = query || pipeline
    val score = priority(QUERY, query) + priority(PIPELINE, pipeline)
    val extensions = buildList {
        if (enabled) {
            add(VK_KHR_ACCELERATION_STRUCTURE_EXTENSION_NAME)
            add(VK_KHR_DEFERRED_HOST_OPERATIONS_EXTENSION_NAME)
        }
        if (query) add(VK_KHR_RAY_QUERY_EXTENSION_NAME)
        if (pipeline) add(VK_KHR_RAY_TRACING_PIPELINE_EXTENSION_NAME)
    }

    private fun priority(id: String, supported: Boolean): Int {
        if (!supported) return 0
        return if (ArcRuntime.requested(id) == FeaturePolicy.REQUIRED) 2 else 1
    }

    fun checkRequired() {
        check(query || ArcRuntime.requested(QUERY) != FeaturePolicy.REQUIRED) { "Required VK_KHR_ray_query unavailable" }
        check(pipeline || ArcRuntime.requested(PIPELINE) != FeaturePolicy.REQUIRED) { "Required VK_KHR_ray_tracing_pipeline unavailable" }
    }

    fun enable(stack: MemoryStack, info: VkDeviceCreateInfo) {
        if (!enabled) return
        info.pNext(VkPhysicalDeviceAccelerationStructureFeaturesKHR.calloc(stack).`sType$Default`().accelerationStructure(true))
        if (query) info.pNext(VkPhysicalDeviceRayQueryFeaturesKHR.calloc(stack).`sType$Default`().rayQuery(true))
        if (pipeline) info.pNext(VkPhysicalDeviceRayTracingPipelineFeaturesKHR.calloc(stack).`sType$Default`().rayTracingPipeline(true))
    }

    companion object {

        private const val QUERY = "rayQuery"
        private const val PIPELINE = "rayPipeline"

        fun inspect(
            device: VkPhysicalDevice,
            api: Int,
            profile: VulkanPhysicalDevice.Profile,
            extensions: Set<String>
        ): VulkanRayFeatures {
            val off = VulkanRayFeatures(false, false)
            if (api < VK.VK_API_VERSION_1_2 || !profile.compute || !profile.storageImages) return off
            if (VK_KHR_ACCELERATION_STRUCTURE_EXTENSION_NAME !in extensions || VK_KHR_DEFERRED_HOST_OPERATIONS_EXTENSION_NAME !in extensions) {
                return off
            }

            val query = ArcRuntime.requested(QUERY) != FeaturePolicy.DISABLED && VK_KHR_RAY_QUERY_EXTENSION_NAME in extensions
            val pipeline = ArcRuntime.requested(PIPELINE) != FeaturePolicy.DISABLED && VK_KHR_RAY_TRACING_PIPELINE_EXTENSION_NAME in extensions
            if (!query && !pipeline) return off
            return probe(device, query, pipeline)
        }

        private fun probe(device: VkPhysicalDevice, query: Boolean, pipeline: Boolean): VulkanRayFeatures {
            MemoryStack.stackPush().use { stack ->
                val format = VkFormatProperties.calloc(stack)
                VK.vkGetPhysicalDeviceFormatProperties(device, VK.VK_FORMAT_R32G32B32_SFLOAT, format)
                val core = VkPhysicalDeviceVulkan12Features.calloc(stack).`sType$Default`()
                val acceleration = VkPhysicalDeviceAccelerationStructureFeaturesKHR.calloc(stack).`sType$Default`()
                val inline = VkPhysicalDeviceRayQueryFeaturesKHR.calloc(stack).`sType$Default`()
                val stages = VkPhysicalDeviceRayTracingPipelineFeaturesKHR.calloc(stack).`sType$Default`()
                val features = VkPhysicalDeviceFeatures2.calloc(stack).`sType$Default`().pNext(core).pNext(acceleration)
                if (query) features.pNext(inline)
                if (pipeline) features.pNext(stages)
                VK.vkGetPhysicalDeviceFeatures2(device, features)
                val vertex = format.bufferFeatures() and VK_FORMAT_FEATURE_ACCELERATION_STRUCTURE_VERTEX_BUFFER_BIT_KHR != 0
                val supported = vertex && core.bufferDeviceAddress() && acceleration.accelerationStructure()
                return VulkanRayFeatures(supported && inline.rayQuery(), supported && stages.rayTracingPipeline())
            }
        }
    }
}
