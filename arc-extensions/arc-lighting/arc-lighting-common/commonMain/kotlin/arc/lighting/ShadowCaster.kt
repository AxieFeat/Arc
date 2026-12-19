package arc.lighting

import arc.graphics.vertex.Mesh
import arc.texture.Texture
import korlibs.math.geom.Matrix4

data class ShadowCaster(
    val mesh: Mesh,
    val transform: Matrix4,
    val mask: Texture? = null,
    val cutoff: Float = 0.5f,
    val castsShadow: Boolean = true
)
