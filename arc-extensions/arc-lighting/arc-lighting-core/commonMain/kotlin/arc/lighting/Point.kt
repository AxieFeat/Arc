package arc.lighting

import arc.util.Color
import korlibs.math.geom.Vector3F

data class Point(
    val position: Vector3F,
    val radius: Float,
    override val color: Color = Color.WHITE,
    override val intensity: Float = 1f
) : Light {

    init {
        require(radius > 0f && intensity >= 0f)
    }
}
