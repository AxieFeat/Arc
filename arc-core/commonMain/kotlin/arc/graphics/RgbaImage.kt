package arc.graphics

/**
 * The image takes ownership of [pixels] without copying it.
 *
 * @property width Image width in pixels.
 * @property height Image height in pixels.
 * @property pixels Tightly packed RGBA8 rows, starting at the top left.
 */
class RgbaImage(val width: Int, val height: Int, val pixels: ByteArray) {

    init {
        require(pixels.size == byteCount(width, height)) { "Invalid RGBA image size" }
    }

    /**
     * Returns the pixel at ([x], [y]) as 0xAARRGGBB.
     *
     * @param x Horizontal coordinate.
     * @param y Vertical coordinate.
     *
     * @return Pixel packed into an ARGB integer.
     */
    fun argb(x: Int, y: Int): Int {
        require(x in 0 until width && y in 0 until height) { "Pixel is outside the image" }

        val offset = (y * width + x) * 4
        val red = pixels[offset].toInt() and 0xFF
        val green = pixels[offset + 1].toInt() and 0xFF
        val blue = pixels[offset + 2].toInt() and 0xFF
        val alpha = pixels[offset + 3].toInt() and 0xFF
        return (alpha shl ALPHA_SHIFT) or (red shl 16) or (green shl 8) or blue
    }

    companion object {

        private const val ALPHA_SHIFT = 24

        /**
         * Returns the number of bytes required for an RGBA8 image.
         *
         * @param width Width in pixels.
         * @param height Height in pixels.
         *
         * @return Number of bytes required for tightly packed RGBA8 pixels.
         */
        fun byteCount(width: Int, height: Int): Int {
            require(width > 0 && height > 0) { "Image dimensions must be positive" }
            require(width.toLong() * height <= Int.MAX_VALUE / 4) { "RGBA image is too large" }
            return width * height * 4
        }
    }
}
