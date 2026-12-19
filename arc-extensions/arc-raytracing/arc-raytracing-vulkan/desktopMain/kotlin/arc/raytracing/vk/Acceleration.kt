package arc.raytracing.vk

import arc.vk.VulkanAccess
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRAccelerationStructure as AS
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkAccelerationStructureBuildGeometryInfoKHR
import org.lwjgl.vulkan.VkAccelerationStructureBuildRangeInfoKHR
import org.lwjgl.vulkan.VkAccelerationStructureBuildSizesInfoKHR
import org.lwjgl.vulkan.VkAccelerationStructureCreateInfoKHR
import org.lwjgl.vulkan.VkAccelerationStructureDeviceAddressInfoKHR
import org.lwjgl.vulkan.VkAccelerationStructureGeometryKHR

internal class Acceleration(private val owner: VkRays, private val top: Boolean, private val dynamic: Boolean) : AutoCloseable {

    private val driver = owner.driver
    private val type = if (top) AS.VK_ACCELERATION_STRUCTURE_TYPE_TOP_LEVEL_KHR else AS.VK_ACCELERATION_STRUCTURE_TYPE_BOTTOM_LEVEL_KHR
    private var storage: VulkanAccess.Allocation? = null
    var handle = VK.VK_NULL_HANDLE
        private set
    var address = 0L
        private set
    private var previous = -1

    private fun allocate(stack: MemoryStack, bytes: Long) {
        if ((storage?.size ?: 0) >= bytes) return
        val next = driver.allocate(bytes, AS.VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR)
        val info = VkAccelerationStructureCreateInfoKHR.calloc(stack).`sType$Default`().type(type).buffer(next.handle).size(bytes)
        val output = stack.mallocLong(1)
        try {
            checkStatus(AS.vkCreateAccelerationStructureKHR(driver.handle, info, null, output), "Create acceleration structure")
        } catch (failure: Throwable) {
            next.close()
            throw failure
        }

        close()
        handle = output[0]
        storage = next
        val query = VkAccelerationStructureDeviceAddressInfoKHR.calloc(stack).`sType$Default`().accelerationStructure(handle)
        address = AS.vkGetAccelerationStructureDeviceAddressKHR(driver.handle, query)
        owner.stats.accelerationBytes += next.size
    }

    fun build(stack: MemoryStack, geometry: VkAccelerationStructureGeometryKHR.Buffer, count: Int, update: Boolean) {
        val refit = dynamic && update && previous == count
        val mode = if (refit) AS.VK_BUILD_ACCELERATION_STRUCTURE_MODE_UPDATE_KHR else AS.VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR
        val flags = if (dynamic) AS.VK_BUILD_ACCELERATION_STRUCTURE_ALLOW_UPDATE_BIT_KHR or
                AS.VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_BUILD_BIT_KHR else AS.VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR
        val infos = VkAccelerationStructureBuildGeometryInfoKHR.calloc(1, stack)
        // LWJGL cannot derive the count shared by pGeometries and ppGeometries.
        val info = infos[0].`sType$Default`().type(type).flags(flags).mode(mode)
        info.geometryCount(geometry.remaining()).pGeometries(geometry)
        val sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc(stack).`sType$Default`()
        AS.vkGetAccelerationStructureBuildSizesKHR(driver.handle, AS.VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR, info, stack.ints(count), sizes)
        allocate(stack, sizes.accelerationStructureSize())
        val scratch = if (refit) sizes.updateScratchSize() else sizes.buildScratchSize()
        info.scratchData().deviceAddress(owner.scratch(scratch))
        info.dstAccelerationStructure(handle)
        if (refit) info.srcAccelerationStructure(handle)
        val range = VkAccelerationStructureBuildRangeInfoKHR.calloc(stack).primitiveCount(count)
        val command = driver.command
        owner.barrier(stack, command)
        AS.vkCmdBuildAccelerationStructuresKHR(command, infos, stack.pointers(range.address()))
        owner.barrier(stack, command)
        previous = count
        when {
            refit -> owner.stats.refits++
            top -> owner.stats.sceneBuilds++
            else -> owner.stats.geometryBuilds++
        }
    }

    override fun close() {
        val old = handle
        if (old == VK.VK_NULL_HANDLE) return
        driver.retire { AS.vkDestroyAccelerationStructureKHR(driver.handle, old, null) }
        storage?.let {
            owner.stats.accelerationBytes -= it.size
            it.close()
        }
        storage = null
        handle = VK.VK_NULL_HANDLE
        previous = -1
    }
}
