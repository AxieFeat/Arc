package arc.samples

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class ControlFrameTest {

    // Independent ARGB reference for seed zero, in screenshot row order.
    private val colors = intArrayOf(
        0xFFFF644E.toInt(), 0xFFFFB63D.toInt(),
        0xFF16B99A.toInt(), 0xFF37B9EF.toInt(),
        0xFF7252DF.toInt(), 0xFFEE528E.toInt()
    )

    @Test
    fun textureIsPackedTopToBottom() {
        val expected = colors.flatMap {
            listOf((it ushr 16).toByte(), (it ushr 8).toByte(), it.toByte(), (it ushr 24).toByte())
        }

        assertContentEquals(expected.toByteArray(), ControlFrame(0).texture())
        assertContentEquals((expected.drop(4) + expected.take(4)).toByteArray(), ControlFrame(1).texture())
        assertContentEquals(ControlFrame(5).texture(), ControlFrame(-1).texture())
    }

    @Test
    fun acceptsDifferentFrameSizes() {
        for ((width, height) in listOf(720 to 420, 321 to 257, 32 to 32)) {
            ControlFrame(0).verify(width, height) { x, y ->
                reference((x + 0.5) / width, (y + 0.5) / height)
            }
        }
    }

    @Test
    fun detectsSwappedChannels() {
        val failure = assertFailsWith<IllegalStateException> {
            ControlFrame(0).verify(100, 100) { x, y ->
                val color = reference((x + 0.5) / 100, (y + 0.5) / 100)
                // Swap red and blue in the bottom-right corner only.
                if (x == 99 && y == 99) 0xFF8E52EE.toInt() else color
            }
        }

        assertEquals("S01 seed=0 at (99, 99) expected ARGB #ffee528e, got #ff8e52ee", failure.message)
    }

    @Test
    fun rejectsIncorrectReadback() {
        val frame = ControlFrame(0)
        assertFailsWith<IllegalStateException> {
            frame.verify(100, 100) { x, y -> reference(x / 100.0, (99 - y) / 100.0) }
        }
        assertFailsWith<IllegalStateException> {
            frame.verify(100, 100) { x, y -> reference(x / 100.0, y / 100.0) and 0xFFFFFF }
        }
        assertFailsWith<IllegalStateException> {
            frame.verify(100, 100) { x, y -> colors[y * 3 / 100 * 2 + x * 2 / 100] }
        }
    }

    private fun reference(u: Double, v: Double): Int {
        val halfWidth = (v - 0.15) / 3.0
        if (v < 0.75 && kotlin.math.abs(u - 0.5) < halfWidth) return 0xFF13203A.toInt()

        return colors[(v * 3).toInt() * 2 + (u * 2).toInt()]
    }
}
