package arc.font

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt
import org.lwjgl.util.freetype.FreeType as FT

/** Convert packed bitmaps and color glyph alpha to the raster API's eight-bit coverage. */
internal class BitmapCoverage(
    private val width: Int,
    private val height: Int,
    pitch: Int,
    private val mode: Int,
    private val grayLevels: Int
) {

    private val stride = abs(pitch.toLong())
    private val reversed = pitch < 0
    val sourceSize: Int

    init {
        checkDimensions(width, height)
        if (width == 0 || height == 0) {
            sourceSize = 0
        } else {
            val rowBytes = when (mode) {
                FT.FT_PIXEL_MODE_GRAY -> width.toLong()
                FT.FT_PIXEL_MODE_MONO -> (width + Byte.SIZE_BITS - 1L) / Byte.SIZE_BITS
                FT.FT_PIXEL_MODE_GRAY2 -> (width + 3L) / 4
                FT.FT_PIXEL_MODE_GRAY4 -> (width + 1L) / 2
                FT.FT_PIXEL_MODE_BGRA -> width * 4L
                else -> error("Unsupported glyph bitmap mode $mode")
            }
            require(stride >= rowBytes && stride * height <= Int.MAX_VALUE) { "Invalid glyph bitmap pitch" }
            sourceSize = (stride * height).toInt()
        }
    }

    fun read(source: ByteBuffer): ByteArray {
        require(sourceSize <= source.remaining())
        val pixels = ByteArray(width * height)
        if (sourceSize == 0) return pixels
        for (row in 0 until height) {
            val start = source.position() + ((if (reversed) height - row - 1 else row) * stride).toInt()
            val target = row * width
            if (mode == FT.FT_PIXEL_MODE_GRAY && grayLevels == GRAY_LEVELS) {
                source.get(start, pixels, target, width)
            } else {
                for (column in 0 until width) {
                    pixels[target + column] = pixel(source, start, column).toByte()
                }
            }
        }
        return pixels
    }

    @Suppress("MagicNumber") // FreeType bitmaps use high bits first for 1, 2 and 4-bit pixels.
    private fun pixel(source: ByteBuffer, start: Int, column: Int): Int = when (mode) {
        FT.FT_PIXEL_MODE_MONO -> { ((source[start + column / 8].toInt() ushr (7 - column % 8)) and 1) * 255 }
        FT.FT_PIXEL_MODE_GRAY2 -> { ((source[start + column / 4].toInt() ushr (6 - column % 4 * 2)) and 3) * 85 }
        FT.FT_PIXEL_MODE_GRAY4 -> { ((source[start + column / 2].toInt() ushr (4 - column % 2 * 4)) and 15) * 17 }
        FT.FT_PIXEL_MODE_GRAY -> {
            require(grayLevels in 2..GRAY_LEVELS)
            source[start + column].toUByte().toInt().coerceAtMost(grayLevels - 1) * 255 / (grayLevels - 1)
        }
        FT.FT_PIXEL_MODE_BGRA -> { source[start + column * 4 + 3].toUByte().toInt() }
        else -> { error("Unsupported glyph bitmap mode $mode") }
    }

    fun raster(pixels: ByteArray, left: Int, top: Int, scale: Float): RasterGlyph {
        require(scale.isFinite() && scale > 0f)
        require(pixels.size == width * height)
        if (scale == 1f) return RasterGlyph(width, height, left, top, pixels)
        val scaledWidth = scaledDimension(width, scale)
        val scaledHeight = scaledDimension(height, scale)
        checkDimensions(scaledWidth, scaledHeight)
        val coverage = if (scaledWidth == width && scaledHeight == height) pixels else resize(pixels, scaledWidth, scaledHeight)
        return RasterGlyph(scaledWidth, scaledHeight, (left * scale).roundToInt(), (top * scale).roundToInt(), coverage)
    }

    private fun resize(source: ByteArray, targetWidth: Int, targetHeight: Int): ByteArray {
        val target = ByteArray(targetWidth * targetHeight)
        if (target.isEmpty()) return target
        val ratioX = width.toFloat() / targetWidth
        val ratioY = height.toFloat() / targetHeight
        for (row in 0 until targetHeight) {
            val y = ((row + 0.5f) * ratioY - 0.5f).coerceIn(0f, height - 1f)
            val top = y.toInt()
            val bottom = minOf(top + 1, height - 1)
            for (column in 0 until targetWidth) {
                val x = ((column + 0.5f) * ratioX - 0.5f).coerceIn(0f, width - 1f)
                val left = x.toInt()
                val right = minOf(left + 1, width - 1)
                val upper = mix(source[top * width + left], source[top * width + right], x - left)
                val lower = mix(source[bottom * width + left], source[bottom * width + right], x - left)
                target[row * targetWidth + column] = (upper + (lower - upper) * (y - top)).roundToInt().toByte()
            }
        }
        return target
    }

    private fun mix(first: Byte, second: Byte, fraction: Float): Float {
        val start = first.toUByte().toInt()
        return start + (second.toUByte().toInt() - start) * fraction
    }

    private companion object {

        private const val GRAY_LEVELS = 256
        private const val MAX_GLYPH_BYTES = 16L * 1024 * 1024

        private fun checkDimensions(width: Int, height: Int) {
            require(width >= 0 && height >= 0 && width.toLong() * height <= MAX_GLYPH_BYTES) { "Glyph bitmap exceeds 16MiB budget" }
        }

        private fun scaledDimension(size: Int, scale: Float) = if (size == 0) 0 else maxOf(1, (size * scale).roundToInt())
    }
}
