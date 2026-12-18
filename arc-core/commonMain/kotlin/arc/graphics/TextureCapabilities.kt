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
 * @property depthSampling Expose a depth-only view.
 * @property hdr Render and sample half-float colors.
 * @property maxColors Maximum color outputs.
 * @property maxSamples Maximum supported RGBA8 sample count for automatic resolve.
 */
data class TextureCapabilities(
    val rgba8: Boolean = false,
    val targets: Boolean = false,
    val depthSampling: Boolean = false,
    val hdr: Boolean = false,
    val maxColors: Int = 1,
    val maxSamples: Int = 1
) {

    /**
     * Query one image use.
     */
    fun supports(
        format: PixelFormat,
        usage: TextureUsage,
        dimensions: Int = 2,
        samples: Int = 1,
        filtering: TextureSampling? = null
    ): Boolean {
        if (dimensions != 2 || samples !in 1..maxSamples || samples.countOneBits() != 1) return false
        return when (usage) {
            TextureUsage.SAMPLED -> samples == 1 && sampleable(format, filtering)
            TextureUsage.COLOR_ATTACHMENT -> targets && filtering == null &&
                    renderable(format, samples)
            TextureUsage.DEPTH_STENCIL_ATTACHMENT -> targets && format == PixelFormat.DEPTH_STENCIL && filtering == null
        }
    }

    private fun renderable(format: PixelFormat, samples: Int): Boolean =
        format == PixelFormat.RGBA8 || format == PixelFormat.RGBA16F && hdr && samples == 1

    private fun sampleable(format: PixelFormat, filtering: TextureSampling?): Boolean = when (format) {
        PixelFormat.RGBA8 -> rgba8
        PixelFormat.RGBA16F -> hdr
        PixelFormat.DEPTH_STENCIL -> depthSampling && filtering != TextureSampling.LINEAR
    }
}
