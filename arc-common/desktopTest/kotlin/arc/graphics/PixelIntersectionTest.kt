package arc.graphics

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

internal class PixelIntersectionTest {

    @Test
    fun reusesEitherUnchangedRegion() {
        val outer = PixelRect(-2, -3, 16, 32)
        val inner = PixelRect(1, 2, 4, 8)
        assertSame(inner, inner.intersect(outer))
        assertSame(inner, outer.intersect(inner))
        assertSame(inner, inner.intersect(inner.copy()))
        val partial = PixelRect(-3, -2, 8, 4)
        val strip = PixelRect(0, -3, 2, 4)
        val overlap = partial.intersect(strip)
        assertNotSame(partial, overlap)
        assertNotSame(strip, overlap)
        assertEquals(PixelRect(0, -2, 2, 3), overlap)
    }

    @Test
    fun preservesEmptyOrigins() {
        val bounds = PixelRect(0, 0, 4, 4)
        val inside = PixelRect(2, 1, 0, 2)
        assertSame(inside, bounds.intersect(inside))
        assertEquals(PixelRect(8, 1, 0, 2), bounds.intersect(PixelRect(8, 1, 2, 2)))
        assertEquals(PixelRect(1, 8, 2, 0), bounds.intersect(PixelRect(1, 8, 2, 2)))
        assertEquals(PixelRect(0, 0, 0, 0), bounds.intersect(PixelRect(-3, -3, 0, 0)))
        val outside = PixelRect(Int.MAX_VALUE, 1, 0, 2)
        assertSame(outside, outside.intersect(bounds))
    }

    @Test
    fun retainsWideEdgeArithmetic() {
        val high = PixelRect(Int.MAX_VALUE - 1, Int.MIN_VALUE, Int.MAX_VALUE, Int.MAX_VALUE)
        val section = PixelRect(Int.MAX_VALUE, Int.MIN_VALUE + 1, 4, 3)
        assertSame(section, high.intersect(section))
        val low = PixelRect(Int.MIN_VALUE, Int.MIN_VALUE, Int.MAX_VALUE, Int.MAX_VALUE)
        val other = PixelRect(0, 0, Int.MAX_VALUE, Int.MAX_VALUE)
        assertEquals(PixelRect(0, 0, 0, 0), low.intersect(other))
    }

    @Test
    fun matchesWideRangeOracle() {
        val random = Random(31)
        val coordinates = intArrayOf(Int.MIN_VALUE, Int.MIN_VALUE + 1, -3, -1, 0, 1, 3, Int.MAX_VALUE - 1, Int.MAX_VALUE)
        val extents = intArrayOf(0, 1, 2, 4, Int.MAX_VALUE - 1, Int.MAX_VALUE)
        fun region() = PixelRect(coordinates.random(random), coordinates.random(random), extents.random(random), extents.random(random))
        val pairs = 4096
        repeat(pairs) {
            val first = region()
            val second = region()
            val x = maxOf(first.x, second.x)
            val y = maxOf(first.y, second.y)
            val width = extent(x, first.x.toLong() + first.width, second.x.toLong() + second.width)
            val height = extent(y, first.y.toLong() + first.height, second.y.toLong() + second.height)
            val expected = PixelRect(x, y, width, height)
            assertEquals(expected, first.intersect(second))
            assertEquals(expected, second.intersect(first))
        }
    }

    private fun extent(start: Int, firstEnd: Long, secondEnd: Long): Int =
        if (firstEnd <= start || secondEnd <= start) 0 else (minOf(firstEnd, secondEnd) - start).toInt()
}
