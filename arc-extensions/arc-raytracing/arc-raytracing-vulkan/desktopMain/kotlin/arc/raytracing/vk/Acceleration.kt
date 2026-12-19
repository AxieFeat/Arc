package arc.raytracing.vk

import arc.graphics.vertex.IndexType
import arc.graphics.vertex.Mesh
import arc.raytracing.GeometryUsage
import arc.raytracing.RayScene
import arc.raytracing.RayTriangles
import arc.raytracing.RayTracingGeometry
import arc.vk.VulkanAccess
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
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

@Suppress("MagicNumber")
internal class VkGeometry(
    val owner: VkRays,
    override val mesh: Mesh,
    val usage: GeometryUsage
) : RayTracingGeometry {

    val structure = Acceleration(owner, false, usage == GeometryUsage.DYNAMIC)
    var version = 0L
        private set

    override fun rebuild(topologyChanged: Boolean) {
        owner.checkOpen()
        check(version >= 0)
        val input = RayTriangles(mesh, owner.capabilities.maxTriangles)
        val indices = input.indices
        val vertices = owner.driver.geometry(input.range.buffer, input.range.offset, input.vertexBytes)

        MemoryStack.stackPush().use { stack ->
            val geometry = VkAccelerationStructureGeometryKHR.calloc(1, stack)
            geometry[0].`sType$Default`().geometryType(AS.VK_GEOMETRY_TYPE_TRIANGLES_KHR)
            val triangles = geometry[0].geometry().triangles().`sType$Default`()
                .vertexFormat(VK.VK_FORMAT_R32G32B32_SFLOAT)
                .vertexStride(input.layout.stride.toLong())
                .maxVertex(input.stream.vertices - input.bias - 1)
            triangles.vertexData().deviceAddress(vertices + input.offset - input.range.offset)
            if (indices == null) {
                triangles.indexType(AS.VK_INDEX_TYPE_NONE_KHR)
            } else {
                val index = owner.driver.geometry(indices.range.buffer, indices.offset, indices.activeBytes)
                triangles.indexType(if (indices.type == IndexType.UINT16) VK.VK_INDEX_TYPE_UINT16 else VK.VK_INDEX_TYPE_UINT32)
                triangles.indexData().deviceAddress(index)
            }
            structure.build(stack, geometry, mesh.count / 3, !topologyChanged)
        }
        version++
    }

    override fun close() {
        if (version < 0) return
        version = -1L
        structure.close()
        owner.forget(this)
    }
}

@Suppress("MagicNumber")
internal class VkScene(val owner: VkRays) : RayScene(owner.capabilities.maxInstances) {

    val structure = Acceleration(owner, true, true)

    override fun revision(geometry: RayTracingGeometry): Long {
        require(geometry is VkGeometry && geometry.owner === owner && geometry.version > 0) { "Foreign or closed geometry" }
        return geometry.version
    }

    override fun record(refit: Boolean) {
        owner.checkOpen()
        require(instances.size <= Int.MAX_VALUE / 64)
        val bytes = maxOf(1, instances.size) * 64
        val data = MemoryUtil.memCalloc(bytes)
        try {
            for (item in instances) {
                revision(item.geometry)
                with(item.transform) {
                    data.putFloat(v00).putFloat(v01).putFloat(v02).putFloat(v03)
                    data.putFloat(v10).putFloat(v11).putFloat(v12).putFloat(v13)
                    data.putFloat(v20).putFloat(v21).putFloat(v22).putFloat(v23)
                }
                data.putInt(item.id or (item.mask shl 24))
                data.putInt(AS.VK_GEOMETRY_INSTANCE_TRIANGLE_FACING_CULL_DISABLE_BIT_KHR shl 24)
                data.putLong((item.geometry as VkGeometry).structure.address)
            }
            val flags = AS.VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR
            owner.driver.allocate(bytes.toLong(), flags, mapped = true).use { upload ->
                upload.write(data.clear())
                require(upload.address % 16 == 0L)
                MemoryStack.stackPush().use { stack ->
                    val geometry = VkAccelerationStructureGeometryKHR.calloc(1, stack)
                    geometry[0].`sType$Default`().geometryType(AS.VK_GEOMETRY_TYPE_INSTANCES_KHR)
                    geometry[0].geometry().instances().`sType$Default`().data().deviceAddress(upload.address)
                    structure.build(stack, geometry, instances.size, refit)
                }
            }
        } finally {
            MemoryUtil.memFree(data)
        }
    }

    override fun destroy() {
        structure.close()
        owner.forget(this)
    }
}
