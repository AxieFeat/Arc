package arc.raytracing

import korlibs.math.geom.Matrix4

interface RayTracingInstance {

    val geometry: RayTracingGeometry
    val id: Int
    var transform: Matrix4
    var mask: Int
}
