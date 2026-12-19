package arc.raytracing.d3d12

import arc.graphics.vertex.Mesh
import arc.raytracing.GeometryUsage
import arc.raytracing.RayTracingGeometry
import arc.raytracing.RayTriangles

internal class Geometry(
    val owner: DxrDevice,
    override val mesh: Mesh,
    private val usage: GeometryUsage
) : RayTracingGeometry {

    val structure = Structure(owner, false)
    var revision = 0L
        private set

    override fun rebuild(topologyChanged: Boolean) {
        check(revision >= 0)
        val input = RayTriangles(mesh, owner.capabilities.maxTriangles)
        val vertices = owner.driver.geometry(input.range.buffer, input.range.offset, input.vertexBytes)
        val index = input.indices
        val indices = index?.let { owner.driver.geometry(it.range.buffer, it.offset, it.activeBytes) }
        structure.build(intArrayOf(
            vertices, input.offset.toInt(), input.layout.stride, input.stream.vertices - input.bias,
            indices ?: 0, index?.offset?.toInt() ?: 0, index?.type?.bytes ?: 0, index?.count ?: 0,
            if (usage == GeometryUsage.DYNAMIC) 1 else 0
        ), !topologyChanged)
        revision++
    }

    override fun close() {
        if (revision < 0) return
        revision = -1L
        structure.release(this)
    }
}
