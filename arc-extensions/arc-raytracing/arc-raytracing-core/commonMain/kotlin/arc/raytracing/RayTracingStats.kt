package arc.raytracing

class RayTracingStats(
    var geometryBuilds: Int = 0,
    var sceneBuilds: Int = 0,
    var refits: Int = 0,
    var scratchBytes: Long = 0,
    var accelerationBytes: Long = 0
)
