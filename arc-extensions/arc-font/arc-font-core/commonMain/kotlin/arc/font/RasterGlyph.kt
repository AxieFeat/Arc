package arc.font

/**
 * Row-major, eight-bit coverage. Pixel bearings locate the bitmap relative to its baseline.
 */
class RasterGlyph(val width: Int, val height: Int, val left: Int, val top: Int, alpha: ByteArray) {

    private val coverage = alpha.copyOf()

    init {
        require(width >= 0 && height >= 0 && width.toLong() * height == alpha.size.toLong())
    }

    val alpha: ByteArray get() = coverage.copyOf()
}
