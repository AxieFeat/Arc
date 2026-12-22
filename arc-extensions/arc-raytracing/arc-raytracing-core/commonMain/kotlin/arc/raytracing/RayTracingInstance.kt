package arc.raytracing

import korlibs.math.geom.Matrix4

interface RayTracingInstance {

    val geometry: RayTracingGeometry
    val id: Int
    /** Finite invertible affine transform in world space. */
    var transform: Matrix4
    var mask: Int
}
