package arc.graphics

/**
 * Checks all optional raster features before changing any native state.
 *
 * @param state State to apply to subsequent draws.
 */
fun RenderCapabilities.requireRaster(state: RasterState) {
    val polygonSupported = when (state.polygonMode) {
        PolygonMode.FILL -> true
        PolygonMode.LINE -> linePolygonMode
        PolygonMode.POINT -> pointPolygonMode
    }
    require(polygonSupported) { "Unsupported polygon mode ${state.polygonMode}" }
    require(!state.logicOperation || logicOperations) { "Logic operations are unsupported" }
    require(!state.sampleCoverage || sampleCoverage) { "Sample coverage is unsupported" }
    require(!state.sampleMask || sampleMask) { "Sample masks are unsupported" }
    require(state.clipDistances.all { it < maxClipDistances }) { "Clip distance exceeds the context limit $maxClipDistances" }
}

/**
 * Clips a pixel rectangle without overflowing when an edge is outside the target.
 *
 * @param other Rectangle to intersect with this one.
 *
 * @return Rectangle common to both regions.
 */
fun PixelRect.intersect(other: PixelRect): PixelRect {
    val left = maxOf(x, other.x)
    val bottom = maxOf(y, other.y)
    val right = minOf(x.toLong() + width, other.x.toLong() + other.width)
    val top = minOf(y.toLong() + height, other.y.toLong() + other.height)

    val clippedWidth = (right - left).coerceAtLeast(0L).toInt()
    val clippedHeight = (top - bottom).coerceAtLeast(0L).toInt()
    fun unchanged(region: PixelRect): Boolean {
        val sameOrigin = left == region.x && bottom == region.y
        return sameOrigin && clippedWidth == region.width && clippedHeight == region.height
    }
    if (unchanged(this)) return this
    if (unchanged(other)) return other
    return PixelRect(left, bottom, clippedWidth, clippedHeight)
}
