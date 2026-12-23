package arc.lighting

import arc.util.Color
import arc.texture.Texture
import korlibs.math.geom.Vector3F
import kotlin.math.pow

class PbrBuilder {

    var color = Color.WHITE
    var albedo: Texture? = null
    var normal: Texture? = null
    var roughness = 0.6f
    var metallic = 0f
    var emissive = Vector3F(0f, 0f, 0f)
    var occlusion = 1f

    internal fun build(): PbrMaterial {
        val base = Vector3F(linear(color.red), linear(color.green), linear(color.blue))
        return PbrMaterial(base, roughness, metallic, normal, albedo, emissive, occlusion)
    }

    private fun linear(channel: Int): Float {
        val value = channel / CHANNEL_MAX
        if (value <= SRGB_CUTOFF) return value / SRGB_SCALE

        return ((value + SRGB_OFFSET) / (1f + SRGB_OFFSET)).pow(SRGB_GAMMA)
    }

    private companion object {

        const val CHANNEL_MAX = 255f
        const val SRGB_CUTOFF = 0.04045f
        const val SRGB_SCALE = 12.92f
        const val SRGB_OFFSET = 0.055f
        const val SRGB_GAMMA = 2.4f
    }
}
