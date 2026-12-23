package arc.vk.device

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRPortabilitySubset.VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PORTABILITY_SUBSET_FEATURES_KHR
import org.lwjgl.vulkan.VK10.VK_POLYGON_MODE_FILL
import org.lwjgl.vulkan.VK10.VK_POLYGON_MODE_LINE
import org.lwjgl.vulkan.VK10.VK_POLYGON_MODE_POINT
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_PATCH_LIST
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_FAN
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP
import org.lwjgl.vulkan.VkDeviceCreateInfo
import org.lwjgl.vulkan.VkPhysicalDeviceAccelerationStructureFeaturesKHR
import org.lwjgl.vulkan.VkPhysicalDevicePortabilitySubsetFeaturesKHR
import org.lwjgl.vulkan.VkPhysicalDeviceVulkan12Features

class VulkanGeometryPortabilityTest {

    @Test
    fun requiresAlignedStrides() {
        for (invalid in listOf(0, -1, 3)) {
            assertThrows(IllegalArgumentException::class.java) { VulkanGeometryPortability(invalid, false, pointPolygons = false) }
        }
        val subset = VulkanGeometryPortability(4, false, pointPolygons = false)
        val negativeAligned = -4
        val betweenMultiples = 6
        for (stride in listOf(negativeAligned, 0, 3, betweenMultiples, Int.MAX_VALUE)) {
            val failure = assertThrows(IllegalArgumentException::class.java) { subset.requireStride(2, stride) }
            assertTrue(failure.message.orEmpty().contains("binding 2 has stride $stride"))
        }
        for (stride in listOf(4, 8, Int.MAX_VALUE - 3)) {
            subset.requireStride(2, stride)
        }
        VulkanGeometryPortability(1, false, pointPolygons = false).requireStride(0, Int.MAX_VALUE)
    }

    @Test
    fun checksTriangleFans() {
        val supported = VulkanGeometryPortability(1, true, pointPolygons = false)
        val restricted = VulkanGeometryPortability(1, false, pointPolygons = false)
        supported.requireTopology(VK_PRIMITIVE_TOPOLOGY_TRIANGLE_FAN)
        assertThrows(IllegalArgumentException::class.java) { restricted.requireTopology(VK_PRIMITIVE_TOPOLOGY_TRIANGLE_FAN) }
        for (mode in listOf(VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST, VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP, VK_PRIMITIVE_TOPOLOGY_PATCH_LIST)) {
            restricted.requireTopology(mode)
        }
    }

    @Test
    fun keepsLineAndPointIndependent() {
        val lines = VulkanGeometryPortability(4, triangleFans = true, pointPolygons = false)
        val both = VulkanGeometryPortability(4, triangleFans = false, pointPolygons = true)
        lines.requirePolygonMode(VK_POLYGON_MODE_FILL, discard = false)
        lines.requirePolygonMode(VK_POLYGON_MODE_LINE, discard = false)
        lines.requirePolygonMode(VK_POLYGON_MODE_POINT, discard = true)
        assertThrows(IllegalArgumentException::class.java) { lines.requirePolygonMode(VK_POLYGON_MODE_POINT, discard = false) }
        both.requirePolygonMode(VK_POLYGON_MODE_POINT, discard = false)
    }

    @Test
    fun preservesDeviceFeatureChain() {
        MemoryStack.stackPush().use { stack ->
            for (fans in listOf(false, true)) {
                for (points in listOf(false, true)) {
                    checkFeatureChain(stack, fans, points)
                }
            }
        }
    }

    private fun checkFeatureChain(stack: MemoryStack, fans: Boolean, points: Boolean) {
        val core = VkPhysicalDeviceVulkan12Features.calloc(stack).`sType$Default`().drawIndirectCount(true)
        val ray = VkPhysicalDeviceAccelerationStructureFeaturesKHR.calloc(stack).`sType$Default`().accelerationStructure(true)
        val info = VkDeviceCreateInfo.calloc(stack).`sType$Default`().pNext(ray).pNext(core)
        VulkanGeometryPortability(4, fans, points).enable(stack, info)
        val enabled = VkPhysicalDevicePortabilitySubsetFeaturesKHR.create(info.pNext())
        assertEquals(VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_PORTABILITY_SUBSET_FEATURES_KHR, enabled.sType())
        assertEquals(fans, enabled.triangleFans())
        assertEquals(points, enabled.pointPolygons())
        assertFalse(enabled.vertexAttributeAccessBeyondStride())
        assertFalse(enabled.tessellationPointMode())
        assertEquals(core.address(), enabled.pNext())
        val previous = VkPhysicalDeviceVulkan12Features.create(enabled.pNext())
        assertTrue(previous.drawIndirectCount())
        assertEquals(ray.address(), previous.pNext())
        assertTrue(VkPhysicalDeviceAccelerationStructureFeaturesKHR.create(previous.pNext()).accelerationStructure())
    }
}
