package arc.lighting

import arc.util.Color
import korlibs.math.geom.Vector3F

data class Directional(
    val direction: Vector3F,
    override val color: Color = Color.WHITE,
    override val intensity: Float = 1f
) : Light {

    init {
        require(intensity >= 0f && direction.length > 0f)
    }
}
