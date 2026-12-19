package arc.samples

import arc.graphics.RgbaImage
import kotlin.math.abs

/**
 * S01 uses the same clip coordinates and top-to-bottom RGBA8 texture on every platform.
 */
@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal class ControlFrame(val seed: Int) {

    data class Vertex(val x: Float, val y: Float, val u: Float, val v: Float)

    private val topLeft = Vertex(-1f, 1f, 0f, 0f)
    private val bottomLeft = Vertex(-1f, -1f, 0f, 1f)
    private val bottomRight = Vertex(1f, -1f, 1f, 1f)
    private val topRight = Vertex(1f, 1f, 1f, 0f)

    val background = listOf(topLeft, bottomLeft, bottomRight, bottomRight, topRight, topLeft)

    val triangle = listOf(
        Vertex(-0.4f, -0.5f, 0f, 0f),
        Vertex(0.4f, -0.5f, 0f, 0f),
        Vertex(0f, 0.7f, 0f, 0f)
    )

    private val colors = IntArray(WIDTH * HEIGHT) { index ->
        PALETTE[(index + seed.mod(PALETTE.size)) % PALETTE.size]
    }

    fun texture(): ByteArray {
        val rgba = ByteArray(colors.size * 4)
        colors.forEachIndexed { index, color -> rgba.putRgb(index, color) }
        return rgba
    }

    /**
     * Independent CPU reference sampled at pixel centers. Never use a captured frame as the reference.
     *
     * @param width Width in pixels.
     * @param height Height in pixels.
     *
     * @return Expected frame for the supplied dimensions.
     */
    fun reference(width: Int, height: Int): RgbaImage {
        val pixels = ByteArray(RgbaImage.byteCount(width, height))
        for (y in 0 until height) {
            val v = (y + 0.5) / height
            val row = (v * HEIGHT).toInt() * WIDTH
            val halfWidth = (v - 0.15) / 3.0
            for (x in 0 until width) {
                val u = (x + 0.5) / width
                val inside = v < 0.75 && abs(u - 0.5) < halfWidth
                val color = if (inside) TRIANGLE_COLOR else colors[row + (u * WIDTH).toInt()]
                pixels.putRgb(y * width + x, color)
            }
        }
        return RgbaImage(width, height, pixels)
    }

    private fun ByteArray.putRgb(index: Int, color: Int) {
        this[index * 4] = (color ushr 16).toByte()
        this[index * 4 + 1] = (color ushr 8).toByte()
        this[index * 4 + 2] = color.toByte()
        this[index * 4 + 3] = 0xFF.toByte()
    }

    /**
     * Read opaque ARGB pixels from a top-left origin. Keep the probes away from triangle and texel edges.
     *
     * @param width Width in pixels.
     * @param height Height in pixels.
     * @param pixel Pixel reader used to check the rendered output.
     */
    fun verify(width: Int, height: Int, pixel: (Int, Int) -> Int) {
        require(width >= 32 && height >= 32) { "S01 requires at least 32 x 32 pixels" }

        for (row in 0 until HEIGHT) {
            val y = height * (2 * row + 1) / (2 * HEIGHT)
            expect(pixel, width / 4, y, colors[row * WIDTH])
            expect(pixel, width * 3 / 4, y, colors[row * WIDTH + 1])
        }

        expect(pixel, 0, 0, colors[0])
        expect(pixel, width - 1, 0, colors[1])
        expect(pixel, 0, height - 1, colors[4])
        expect(pixel, width - 1, height - 1, colors[5])

        // The narrow tip points up. These checks also reject an inverted or missing triangle.
        expect(pixel, width / 2, height / 4, TRIANGLE_COLOR)
        expect(pixel, width / 2, height / 2, TRIANGLE_COLOR)
        expect(pixel, width * 3 / 8, height * 5 / 8, TRIANGLE_COLOR)
        expect(pixel, width * 5 / 8, height * 5 / 8, TRIANGLE_COLOR)
        expect(pixel, width * 3 / 8, height / 4, colors[0])
        expect(pixel, width * 5 / 8, height / 4, colors[1])
    }

    private fun expect(pixel: (Int, Int) -> Int, x: Int, y: Int, rgb: Int) {
        val expected = rgb or 0xFF000000.toInt()
        val actual = pixel(x, y)
        check(actual == expected) {
            "S01 seed=$seed at ($x, $y) expected ARGB #${expected.toHexString()}, got #${actual.toHexString()}"
        }
    }

    companion object {

        const val WIDTH = 2
        const val HEIGHT = 3
        const val TRIANGLE_COLOR = 0x13203A

        private val PALETTE = intArrayOf(
            0xFF644E, 0xFFB63D,
            0x16B99A, 0x37B9EF,
            0x7252DF, 0xEE528E
        )
    }
}
