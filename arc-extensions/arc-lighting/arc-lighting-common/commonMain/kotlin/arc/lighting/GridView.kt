package arc.lighting

import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F

data class GridView(
    val camera: Matrix4,
    val eye: Vector3F,
    val near: Float,
    val far: Float,
    val perspective: Boolean
) {

    init {
        require(near > 0f && far > near && far.isFinite())
    }
}
