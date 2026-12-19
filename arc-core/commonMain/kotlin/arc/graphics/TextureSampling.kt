package arc.graphics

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
