package arc.raytracing

data class RayTracingCapabilities(
    val query: Boolean,
    val pipeline: Boolean,
    val maxRecursion: Int,
    val maxInstances: Int,
    val maxTriangles: Int,
    val scratchAlignment: Int
)
