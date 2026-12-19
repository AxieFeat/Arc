package arc.raytracing

data class RayTracingPipelineDescription(
    val generation: String,
    val miss: String,
    val closestHit: String,
    val anyHit: String? = null,
    val recursion: Int = 1
)
