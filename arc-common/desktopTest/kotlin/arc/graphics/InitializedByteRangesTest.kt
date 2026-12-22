package arc.graphics

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("MagicNumber") // The byte offsets and gaps are test vectors.
internal class InitializedByteRangesTest {

    @Test
    fun emptyRangesAndRewritesDoNotInitializeGaps() {
        val ranges = InitializedByteRanges()
        ranges.add(8, 8)
        assertTrue(ranges.contains(8, 8))
        assertFalse(ranges.contains(8, 9))
        ranges.add(16, 20)
        ranges.add(0, 4)
        ranges.add(8, 12)
        ranges.add(1, 3)
        ranges.add(4, 4)
        assertTrue(ranges.contains(8, 12))
        assertFalse(ranges.contains(3, 5))
        assertFalse(ranges.contains(4, 8))
        assertFalse(ranges.contains(11, 17))
        ranges.add(4, 16)
        assertTrue(ranges.contains(0, 20))
        ranges.add(20, Long.MAX_VALUE)
        assertTrue(ranges.contains(Long.MAX_VALUE - 1, Long.MAX_VALUE))
        assertTrue(ranges.contains(0, Long.MAX_VALUE))
    }

    @Test
    fun matchesAByteOracleAcrossDisjointInsertionsAndMerges() {
        val random = Random(2471)
        repeat(30) {
            val ranges = InitializedByteRanges()
            val written = BooleanArray(63)
            val starts = written.indices.shuffled(random)
            for (start in starts) {
                val end = minOf(written.size, start + random.nextInt(5))
                ranges.add(start.toLong(), end.toLong())
                written.fill(true, start, end)
                for (first in 0..written.size) {
                    var complete = true
                    for (last in first..written.size) {
                        if (last > first) complete = complete && written[last - 1]
                        assertEquals(complete, ranges.contains(first.toLong(), last.toLong()))
                    }
                }
            }
        }
    }
}
