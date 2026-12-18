package arc.graphics

import arc.util.pattern.Cleanable

/**
 * Texture minification and magnification filters.
 */
enum class TextureSampling {

    /**
     * Samples the closest texel.
     */
    NEAREST,

    /**
     * Interpolates neighboring texels.
     */
    LINEAR
}

/**
 * Owned sampling state, independent of a borrowed texture's parameters.
 */
interface TextureSampler : Cleanable, ContextResource

/**
 * Sampling and addressing for a two-dimensional texture.
 * @property filtering Filter used for both minification and magnification.
 * @property repeat Repeat the texture outside the unit square. Otherwise clamp to edge.
 */
data class SamplerDescription(val filtering: TextureSampling = TextureSampling.LINEAR, val repeat: Boolean = false)
