package arc.raytracing

import arc.graphics.GraphicsBuffer
import arc.graphics.StorageImage
import arc.graphics.vertex.Mesh
import korlibs.math.geom.Matrix4

enum class GeometryUsage {

    STATIC,
    DYNAMIC
}

data class RayTracingCapabilities(
    val query: Boolean,
    val pipeline: Boolean,
    val maxRecursion: Int,
    val maxInstances: Int,
    val maxTriangles: Int,
    val scratchAlignment: Int
)

class RayTracingStats(
    var geometryBuilds: Int = 0,
    var sceneBuilds: Int = 0,
    var refits: Int = 0,
    var scratchBytes: Long = 0,
    var accelerationBytes: Long = 0
)

interface RayTracingDevice : AutoCloseable {

    val capabilities: RayTracingCapabilities
    val stats: RayTracingStats

    fun createGeometry(mesh: Mesh, usage: GeometryUsage = GeometryUsage.STATIC): RayTracingGeometry

    fun createScene(): RayTracingScene

    fun createQuery(source: String): RayTracingPipeline

    fun createPipeline(description: RayTracingPipelineDescription): RayTracingPipeline
}

interface RayTracingGeometry : AutoCloseable {

    val mesh: Mesh

    /** Call after editing the mesh. Refit is valid only for a matching topology. */
    fun rebuild(topologyChanged: Boolean = true)
}

interface RayTracingInstance {

    val geometry: RayTracingGeometry
    val id: Int
    var transform: Matrix4
    var mask: Int
}

interface RayTracingScene : AutoCloseable {

    fun add(geometry: RayTracingGeometry, transform: Matrix4, id: Int, mask: Int = 255): RayTracingInstance

    fun remove(instance: RayTracingInstance)

    fun build()

    fun update()
}

data class RayTracingPipelineDescription(
    val generation: String,
    val miss: String,
    val closestHit: String,
    val anyHit: String? = null,
    val recursion: Int = 1
)

interface RayTracingShaderTable {

    val stride: Int
    val alignment: Int
}

interface RayTracingPipeline : AutoCloseable {

    val table: RayTracingShaderTable?

    /** One scene, one output, and a persistent storage buffer for hits and history. */
    fun traceRays(scene: RayTracingScene, target: StorageImage, storage: GraphicsBuffer, parameters: IntArray)
}
