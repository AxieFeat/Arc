package arc.graphics

/**
 * Report combinations exposed by Arc for the current device generation.
 * @property rgba8 Enable linear two-dimensional RGBA8 sampling.
 * @property targets Enable single-sample color targets with optional depth and stencil.
 * @property depthSampling Expose a depth-only view.
 * @property hdr Render and sample half-float colors.
 * @property maxColors Maximum color outputs.
 * @property maxSamples Upper bound on power-of-two RGBA8 sample counts for automatic resolve.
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
     *
     * @param format Pixel format being queried.
     * @param usage Operations that the texture must support.
     * @param dimensions Requested texture dimensions.
     * @param samples Sample count used by the operation.
     * @param filtering Filtering mode required by the sampler.
     *
     * @return True if all required texture features are available.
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

    /**
     * Test the whole color/depth configuration without creating a fallback or allocating a target.
     * The texture profile describes formats and sample counts, not maximum target dimensions.
     *
     * @param attachment Exact configuration, including its number of color outputs.
     * @return True when no format, output-count or sample-count fallback is needed.
     */
    fun supports(attachment: Attachment): Boolean = attachment.colors <= maxColors &&
            (attachment.colors == 1 || attachment.samples == 1) &&
            supports(attachment.format, TextureUsage.COLOR_ATTACHMENT, samples = attachment.samples)

    private fun renderable(format: PixelFormat, samples: Int): Boolean =
        format == PixelFormat.RGBA8 || format == PixelFormat.RGBA16F && hdr && samples == 1

    private fun sampleable(format: PixelFormat, filtering: TextureSampling?): Boolean = when (format) {
        PixelFormat.RGBA8 -> rgba8
        PixelFormat.RGBA16F -> hdr
        PixelFormat.DEPTH_STENCIL -> depthSampling && filtering != TextureSampling.LINEAR
    }
}
