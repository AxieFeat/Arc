package arc.graphics

/**
 * Checks all optional raster features before changing any native state.
 */
fun RenderCapabilities.requireRaster(state: RasterState) {
    require(state.polygonMode == PolygonMode.FILL || nonSolidFill) { "Unsupported polygon mode" }
    require(!state.logicOperation || logicOperations) { "Logic operations are unsupported" }
    require(!state.sampleCoverage || sampleCoverage) { "Sample coverage is unsupported" }
    require(!state.sampleMask || sampleMask) { "Sample masks are unsupported" }
    require(state.clipDistances.all { it < maxClipDistances }) { "Clip distance exceeds the context limit $maxClipDistances" }
}

/**
 * Clips a pixel rectangle without overflowing when an edge is outside the target.
 */
fun PixelRect.intersect(other: PixelRect): PixelRect {
    val left = maxOf(x, other.x)
    val bottom = maxOf(y, other.y)
    val right = minOf(x.toLong() + width, other.x.toLong() + other.width)
    val top = minOf(y.toLong() + height, other.y.toLong() + other.height)

    return PixelRect(left, bottom, (right - left).coerceAtLeast(0L).toInt(), (top - bottom).coerceAtLeast(0L).toInt())
}
