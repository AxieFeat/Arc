package arc.raytracing.vk

import arc.raytracing.RayScene
import arc.raytracing.RayTracingGeometry
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRAccelerationStructure as AS
import org.lwjgl.vulkan.VkAccelerationStructureGeometryKHR
import java.nio.ByteBuffer

@Suppress("MagicNumber") // Fields follow the Vulkan instance layout.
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
        val flags = AS.VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR
        owner.driver.allocate(bytes.toLong(), flags, mapped = true).use { upload ->
            require(upload.address % 16 == 0L)
            upload.writeMapped(bytes) { writeInstances(it) }
            MemoryStack.stackPush().use { stack ->
                val geometry = VkAccelerationStructureGeometryKHR.calloc(1, stack)
                geometry[0].`sType$Default`().geometryType(AS.VK_GEOMETRY_TYPE_INSTANCES_KHR)
                geometry[0].geometry().instances().`sType$Default`().data().deviceAddress(upload.address)
                structure.build(stack, geometry, instances.size, refit)
            }
        }
    }

    private fun writeInstances(data: ByteBuffer) {
        if (instances.isEmpty()) {
            // The empty build still has an aligned dummy address.
            repeat(64 / Long.SIZE_BYTES) { data.putLong(0L) }
            return
        }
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
    }

    override fun destroy() {
        structure.close()
        owner.forget(this)
    }
}
