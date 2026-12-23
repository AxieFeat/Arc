package arc.lighting

import arc.texture.Texture
import korlibs.math.geom.Vector3F

data class PbrMaterial(
    val albedo: Vector3F,
    val roughness: Float = 0.6f,
    val metallic: Float = 0f,
    val normal: Texture? = null,
    val texture: Texture? = null,
    val emissive: Vector3F = Vector3F(0f, 0f, 0f),
    val occlusion: Float = 1f
) {

    init {
        require(roughness in 0f..1f && metallic in 0f..1f && occlusion in 0f..1f)
    }
}
