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
    private var storage: Storage? = null
    val handle get() = storage?.handle ?: VK.VK_NULL_HANDLE
    val address get() = storage?.address ?: 0L
    private var previousGeometry = -1L

    private class Storage(val buffer: VulkanAccess.Allocation, val handle: Long, val address: Long)

    private fun allocate(stack: MemoryStack, bytes: Long): Storage {
        val next = driver.allocate(bytes, AS.VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_STORAGE_BIT_KHR)
        var created = VK.VK_NULL_HANDLE
        try {
            val info = VkAccelerationStructureCreateInfoKHR.calloc(stack).`sType$Default`().type(type).buffer(next.handle).size(bytes)
            val output = stack.mallocLong(1)
            checkStatus(AS.vkCreateAccelerationStructureKHR(driver.handle, info, null, output), "Create acceleration structure")
            created = output[0]
            val query = VkAccelerationStructureDeviceAddressInfoKHR.calloc(stack).`sType$Default`().accelerationStructure(created)
            val address = AS.vkGetAccelerationStructureDeviceAddressKHR(driver.handle, query)
            check(address != 0L) { "Acceleration structure has no device address" }
            return Storage(next, created, address)
        } catch (failure: Throwable) {
            if (created != VK.VK_NULL_HANDLE) AS.vkDestroyAccelerationStructureKHR(driver.handle, created, null)
            next.close()
            throw failure
        }
    }

    private fun release(old: Storage) {
        driver.retire { AS.vkDestroyAccelerationStructureKHR(driver.handle, old.handle, null) }
        old.buffer.close()
    }

    fun build(stack: MemoryStack, geometry: VkAccelerationStructureGeometryKHR.Buffer, count: Int, update: Boolean, maxVertex: Int = 0) {
        val command = driver.command
        val flags = if (dynamic) AS.VK_BUILD_ACCELERATION_STRUCTURE_ALLOW_UPDATE_BIT_KHR or
                AS.VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_BUILD_BIT_KHR else AS.VK_BUILD_ACCELERATION_STRUCTURE_PREFER_FAST_TRACE_BIT_KHR
        val infos = VkAccelerationStructureBuildGeometryInfoKHR.calloc(1, stack)
        // LWJGL cannot derive the count shared by pGeometries and ppGeometries.
        val info = infos[0].`sType$Default`().type(type).flags(flags)
        info.geometryCount(geometry.remaining()).pGeometries(geometry)
        val sizes = VkAccelerationStructureBuildSizesInfoKHR.calloc(stack).`sType$Default`()
        AS.vkGetAccelerationStructureBuildSizesKHR(driver.handle, AS.VK_ACCELERATION_STRUCTURE_BUILD_TYPE_DEVICE_KHR, info, stack.ints(count), sizes)
        val current = storage
        val bytes = sizes.accelerationStructureSize()
        val allocated = current?.buffer?.size?.toLong() ?: 0L
        val geometryKey = accelerationGeometryKey(count, maxVertex)
        val refit = canRefitAcceleration(dynamic && update, previousGeometry, geometryKey, allocated, bytes)
        info.mode(if (refit) AS.VK_BUILD_ACCELERATION_STRUCTURE_MODE_UPDATE_KHR else AS.VK_BUILD_ACCELERATION_STRUCTURE_MODE_BUILD_KHR)
        val scratch = if (refit) sizes.updateScratchSize() else sizes.buildScratchSize()
        info.scratchData().deviceAddress(owner.scratch(scratch))
        val range = VkAccelerationStructureBuildRangeInfoKHR.calloc(stack).primitiveCount(count)
        val ranges = stack.pointers(range.address())
        // Keep the previously built structure alive until the replacement command has been recorded.
        val target = current?.takeIf { it.buffer.size >= bytes } ?: allocate(stack, bytes)
        try {
            info.dstAccelerationStructure(target.handle)
            if (refit) info.srcAccelerationStructure(target.handle)
            owner.barrier(stack, command)
            AS.vkCmdBuildAccelerationStructuresKHR(command, infos, ranges)
            owner.barrier(stack, command)
        } catch (failure: Throwable) {
            if (target !== current) release(target)
            throw failure
        }
        publishStorage(target, current, allocated)
        previousGeometry = geometryKey
        when {
            refit -> owner.stats.refits++
            top -> owner.stats.sceneBuilds++
            else -> owner.stats.geometryBuilds++
        }
    }

    private fun publishStorage(target: Storage, current: Storage?, allocated: Long) {
        if (target === current) return
        storage = target
        owner.stats.accelerationBytes += target.buffer.size.toLong() - allocated
        current?.let { release(it) }
    }

    override fun close() {
        val old = storage ?: return
        storage = null
        previousGeometry = -1L
        owner.stats.accelerationBytes -= old.buffer.size
        release(old)
    }
}
