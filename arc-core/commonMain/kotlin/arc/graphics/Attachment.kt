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

    /** Choose the best supported configuration without silently dropping required depth testing. */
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

/**
 * Address one independently renderable view of an image.
 * @property mip Zero-based mip level.
 * @property layer Zero-based array layer.
 * @property face Cube face in +X, -X, +Y, -Y, +Z, -Z order.
 */
data class Subresource(val mip: Int = 0, val layer: Int = 0, val face: Int = 0)

/**
 * Storage for a collection of renderable views.
 * @property base Largest view.
 * @property levels Number of mip levels.
 * @property layers Number of layers.
 * @property cube Allocate six square faces per layer.
 */
data class TextureDescription(val base: Attachment, val levels: Int = 1, val layers: Int = 1, val cube: Boolean = false) {

    init {
        require(levels in 1..(Int.SIZE_BITS - maxOf(base.width, base.height).countLeadingZeroBits()))
        require(layers > 0 && (!cube || base.width == base.height))
    }

    /** Validate and compute the actual dimensions of a view. */
    fun view(key: Subresource): Attachment {
        require(key.layer in 0 until layers && key.face in 0 until (if (cube) CUBE_FACES else 1) && key.mip in 0 until levels)
        return base.copy(width = maxOf(1, base.width shr key.mip), height = maxOf(1, base.height shr key.mip))
    }
}

private const val CUBE_FACES = 6
