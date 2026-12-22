package arc.font

import java.nio.ByteBuffer
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.lwjgl.util.freetype.FreeType as FT

@Suppress("MagicNumber") // Explicit packed pixel, bearing and stride fixtures.
class BitmapCoverageTest {

    @Test
    fun expandsPackedCoverage() {
        val mono = BitmapCoverage(3, 2, -2, FT.FT_PIXEL_MODE_MONO, 2)
        assertArrayEquals(byteArrayOf(-1, 0, -1, 0, -1, 0), mono.read(ByteBuffer.wrap(byteArrayOf(0x40, 0, -96, 0))))
        val gray2 = BitmapCoverage(4, 1, 1, FT.FT_PIXEL_MODE_GRAY2, 4)
        assertArrayEquals(byteArrayOf(0, 85, -86, -1), gray2.read(ByteBuffer.wrap(byteArrayOf(0x1b))))
        val gray4 = BitmapCoverage(2, 1, 1, FT.FT_PIXEL_MODE_GRAY4, 16)
        assertArrayEquals(byteArrayOf(17, -1), gray4.read(ByteBuffer.wrap(byteArrayOf(0x1f))))
    }

    @Test
    fun extractsColorAlphaAndScales() {
        val layout = BitmapCoverage(2, 1, 8, FT.FT_PIXEL_MODE_BGRA, 0)
        val pixels = layout.read(ByteBuffer.wrap(byteArrayOf(10, 20, 30, 0, 40, 50, 60, -1)))
        assertArrayEquals(byteArrayOf(0, -1), pixels)
        val raster = layout.raster(pixels, -2, 3, 2f)
        assertEquals(4, raster.width)
        assertEquals(2, raster.height)
        assertEquals(-4, raster.left)
        assertEquals(6, raster.top)
        assertArrayEquals(byteArrayOf(0, 64, -65, -1, 0, 64, -65, -1), raster.alpha)
    }

    @Test
    fun rejectsInvalidNativeSpans() {
        assertThrows(IllegalArgumentException::class.java) { BitmapCoverage(3, 1, 2, FT.FT_PIXEL_MODE_GRAY, 256) }
        assertThrows(IllegalArgumentException::class.java) { BitmapCoverage(1, 2, Int.MIN_VALUE, FT.FT_PIXEL_MODE_GRAY, 256) }
        val layout = BitmapCoverage(1, 1, 1, FT.FT_PIXEL_MODE_GRAY, 256)
        assertThrows(IllegalArgumentException::class.java) { layout.read(ByteBuffer.allocate(0)) }
        assertThrows(IllegalArgumentException::class.java) { layout.raster(byteArrayOf(0), 0, 0, Float.POSITIVE_INFINITY) }
    }
}
