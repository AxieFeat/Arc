package arc.graphics

/**
 * Requested attachment configuration. Resolve is automatic when the resolved texture is sampled.
 * @property width Base width in pixels.
 * @property height Base height in pixels.
 * @property depthStencil Allocate a depth and stencil attachment.
 * @property format Color representation.
 * @property colors Number of simultaneous color outputs.
 * @property samples Raster samples per pixel.
 */
data class Attachment(
    val width: Int,
    val height: Int,
    val depthStencil: Boolean = true,
    val format: PixelFormat = PixelFormat.RGBA8,
    val colors: Int = 1,
    val samples: Int = 1
) {

    init {
        require(width > 0 && height > 0 && colors > 0)
        require(samples > 0 && samples.countOneBits() == 1)
        require(format != PixelFormat.DEPTH_STENCIL)
    }

    /**
     * Keep the extent and requested depth/stencil attachment. Prefer the requested color format,
     * then the number of outputs, then the largest supported power-of-two sample count no greater
     * than requested. Arc only resolves multisampling for one RGBA8 output.
     *
     * @param profile Texture capabilities reported by the selected backend.
     * @return This description when already supported, or a supported fallback otherwise.
     * @throws IllegalArgumentException If the profile cannot create even a single RGBA8 target.
     */
    fun supportedBy(profile: TextureCapabilities): Attachment {
        require(profile.targets && profile.maxColors > 0 && profile.maxSamples > 0) { "No usable color attachments" }
        val resolvedFormat = if (format == PixelFormat.RGBA16F && !profile.hdr) PixelFormat.RGBA8 else format
        val resolvedColors = minOf(colors, profile.maxColors)
        val resolvedSamples = if (resolvedFormat == PixelFormat.RGBA8 && resolvedColors == 1) {
            minOf(samples, profile.maxSamples.takeHighestOneBit())
        } else 1

        if (resolvedFormat == format && resolvedColors == colors && resolvedSamples == samples) return this
        return copy(format = resolvedFormat, colors = resolvedColors, samples = resolvedSamples)
    }
}

internal const val CUBE_FACES = 6
