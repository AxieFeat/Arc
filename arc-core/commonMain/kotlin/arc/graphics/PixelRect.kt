package arc.graphics

/**
 * Rectangle in render-target pixels, with a lower-left origin. Empty rectangles reject every fragment.
 *
 * @property x Left edge in pixels.
 * @property y Bottom edge in pixels.
 * @property width Nonnegative horizontal extent.
 * @property height Nonnegative vertical extent.
 */
data class PixelRect(val x: Int, val y: Int, val width: Int, val height: Int) {

    /**
     * True when the rectangle covers no pixels.
     */
    val isEmpty: Boolean get() = width == 0 || height == 0

    init {
        require(width >= 0 && height >= 0) { "Pixel rectangle dimensions must be nonnegative" }
    }
}
