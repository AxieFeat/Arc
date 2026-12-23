package arc.raytracing.vk

import arc.graphics.vertex.IndexType
import arc.graphics.vertex.Mesh
import arc.raytracing.GeometryUsage
import arc.raytracing.RayTriangles
import arc.raytracing.RayTracingGeometry
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRAccelerationStructure as AS
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkAccelerationStructureGeometryKHR

@Suppress("MagicNumber") // Offsets follow the acceleration structure input layout.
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
                .maxVertex(input.vertexCount - 1)
            triangles.vertexData().deviceAddress(vertices + input.offset - input.range.offset)
            if (indices == null) {
                triangles.indexType(AS.VK_INDEX_TYPE_NONE_KHR)
            } else {
                val index = owner.driver.geometry(indices.range.buffer, indices.offset, indices.activeBytes)
                triangles.indexType(if (indices.type == IndexType.UINT16) VK.VK_INDEX_TYPE_UINT16 else VK.VK_INDEX_TYPE_UINT32)
                triangles.indexData().deviceAddress(index)
            }
            structure.build(stack, geometry, mesh.count / 3, !topologyChanged, input.vertexCount - 1)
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
