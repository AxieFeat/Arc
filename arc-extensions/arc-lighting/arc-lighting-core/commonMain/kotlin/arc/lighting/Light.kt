package arc.lighting

import arc.util.Color

sealed interface Light {

    val color: Color
    val intensity: Float
}
