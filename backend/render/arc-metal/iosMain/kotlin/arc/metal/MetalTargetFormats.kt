package arc.metal

/** Pixel formats and raster sample count baked into a render pipeline. Dimensions are deliberately absent. */
internal data class MetalTargetFormats(
    val color: ULong,
    val depth: ULong,
    val stencil: ULong,
    val samples: ULong
) {

    fun matches(color: ULong, depth: ULong, stencil: ULong, samples: ULong) =
        this.color == color && this.depth == depth && this.stencil == stencil && this.samples == samples
}
