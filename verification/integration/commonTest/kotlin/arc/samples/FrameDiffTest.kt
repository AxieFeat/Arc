package arc.samples

import arc.graphics.RgbaImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class FrameDiffTest {

    @Test
    fun validatesRgbaBytes() {
        val image = RgbaImage(1, 1, byteArrayOf(-128, 1, -1, 0))
        assertEquals(0x008001FF, image.argb(0, 0))
        assertFailsWith<IllegalArgumentException> { image.argb(1, 0) }
        assertFailsWith<IllegalArgumentException> { image.argb(0, -1) }
        assertFailsWith<IllegalArgumentException> { RgbaImage(1, 1, ByteArray(3)) }
        assertFailsWith<IllegalArgumentException> { RgbaImage.byteCount(0, 1) }
        assertFailsWith<IllegalArgumentException> { RgbaImage.byteCount(Int.MAX_VALUE, Int.MAX_VALUE) }
    }

    @Test
    fun allowsOnlyTriangleEdges() {
        val frame = ControlFrame(0)
        val expected = frame.reference(100, 100)
        val actual = frame.reference(100, 100)
        assertEquals(0, expected.compareFrame(actual).mismatches)

        // Extend the horizontal triangle edge by one pixel, then by two.
        val stride = 100 * 4
        val base = 74 * stride + 50 * 4
        actual.pixels.copyInto(actual.pixels, base + stride, base, base + 4)
        assertEquals(0, expected.compareFrame(actual).mismatches)
        actual.pixels.copyInto(actual.pixels, base + 2 * stride, base, base + 4)
        assertEquals(1, expected.compareFrame(actual).mismatches)

        actual.pixels[3] = 0
        val diff = expected.compareFrame(actual)
        assertEquals(2, diff.mismatches)
        assertEquals(0xFFFF0000.toInt(), diff.image.argb(0, 0))
        assertEquals(0xFF00FF00.toInt(), diff.image.argb(50, 75))
    }
}
