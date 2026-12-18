package arc.lighting

import arc.util.Color
import korlibs.math.geom.Vector3F

sealed interface Light {

    val color: Color
    val intensity: Float
}

data class Directional(
    val direction: Vector3F,
    override val color: Color = Color.WHITE,
    override val intensity: Float = 1f
) : Light {

    init {
        require(intensity >= 0f && direction.length > 0f)
    }
}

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

data class Spot(
    val position: Vector3F,
    val direction: Vector3F,
    val radius: Float,
    val cosine: Float,
    override val color: Color = Color.WHITE,
    override val intensity: Float = 1f
) : Light {

    init {
        require(radius > 0f && intensity >= 0f && direction.length > 0f)
        require(cosine > -1f && cosine < 1f)
    }
}
