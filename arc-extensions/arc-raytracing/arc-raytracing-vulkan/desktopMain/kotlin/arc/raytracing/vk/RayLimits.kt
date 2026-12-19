package arc.raytracing.vk

import arc.raytracing.RayTracingCapabilities
import arc.vk.VulkanAccess
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkPhysicalDeviceAccelerationStructurePropertiesKHR
import org.lwjgl.vulkan.VkPhysicalDeviceProperties2
import org.lwjgl.vulkan.VkPhysicalDeviceRayTracingPipelinePropertiesKHR

internal class RayLimits(driver: VulkanAccess, query: Boolean, pipeline: Boolean) {

    val capabilities: RayTracingCapabilities
    val stages = VkPhysicalDeviceRayTracingPipelinePropertiesKHR.create().`sType$Default`()

    init {
        MemoryStack.stackPush().use { stack ->
            val acceleration = VkPhysicalDeviceAccelerationStructurePropertiesKHR.calloc(stack).`sType$Default`()
            val info = VkPhysicalDeviceProperties2.calloc(stack).`sType$Default`().pNext(acceleration)
            if (pipeline) info.pNext(stages)
            VK.vkGetPhysicalDeviceProperties2(driver.physical, info)
            capabilities = RayTracingCapabilities(
                query, pipeline, stages.maxRayRecursionDepth(),
                acceleration.maxInstanceCount().coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                acceleration.maxPrimitiveCount().coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                acceleration.minAccelerationStructureScratchOffsetAlignment()
            )
        }
    }
}

internal fun checkStatus(code: Int, operation: String) {
    check(code == VK.VK_SUCCESS) { "$operation failed with VkResult $code" }
}

internal fun Long.align(alignment: Int) = (this + alignment - 1) and -alignment.toLong()
