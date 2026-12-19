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
     * Choose the best supported configuration without silently dropping required depth testing.
     *
     * @param profile Texture capabilities reported by the selected backend.
     *
     * @return Attachment description adjusted to the available texture features.
     */
    fun supportedBy(profile: TextureCapabilities): Attachment {
        require(profile.targets)
        val hdr = format == PixelFormat.RGBA16F && profile.hdr
        return copy(
            format = if (hdr) format else PixelFormat.RGBA8,
            colors = colors.coerceAtMost(profile.maxColors),
            samples = if (hdr || colors > 1) 1 else samples.coerceAtMost(profile.maxSamples)
        )
    }
}

internal const val CUBE_FACES = 6
