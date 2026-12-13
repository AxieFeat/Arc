package arc.graphics

/**
 * GPU pixel representation, independent of the source file encoding.
 */
enum class PixelFormat {

    /** Four linear eight-bit color channels. */
    RGBA8,

    /** Four half-precision floating-point channels. */
    RGBA16F,

    /** A combined depth and stencil attachment. */
    DEPTH_STENCIL
}

/**
 * Intended image access.
 */
enum class TextureUsage {

    /** Read with a sampler. */
    SAMPLED,

    /** Render to a color attachment. */
    COLOR_ATTACHMENT,

    /** Render with depth and stencil testing. */
    DEPTH_STENCIL_ATTACHMENT
}

/**
 * Report combinations exposed by Arc for the current device generation.
 * @property rgba8 Enable linear two-dimensional RGBA8 sampling.
 * @property targets Enable single-sample color targets with optional depth and stencil.
 */
data class TextureCapabilities(val rgba8: Boolean = false, val targets: Boolean = false) {

    /**
     * Query one image use. Depth attachments are private to the render target and have no sampler.
     */
    fun supports(
        format: PixelFormat,
        usage: TextureUsage,
        dimensions: Int = 2,
        samples: Int = 1,
        filtering: TextureSampling? = null
    ): Boolean {
        if (dimensions != 2 || samples != 1) return false
        return when (usage) {
            TextureUsage.SAMPLED -> rgba8 && format == PixelFormat.RGBA8
            TextureUsage.COLOR_ATTACHMENT -> targets && format == PixelFormat.RGBA8 && filtering == null
            TextureUsage.DEPTH_STENCIL_ATTACHMENT -> targets && format == PixelFormat.DEPTH_STENCIL && filtering == null
        }
    }
}
