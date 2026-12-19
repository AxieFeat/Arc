package arc.raytracing

import arc.graphics.vertex.Mesh

interface RayTracingGeometry : AutoCloseable {

    val mesh: Mesh

    /**
     * Call after editing the mesh. Refit is valid only for a matching topology.
     *
     * @param topologyChanged Whether the primitive topology has changed since the previous build.
     */
    fun rebuild(topologyChanged: Boolean = true)
}
