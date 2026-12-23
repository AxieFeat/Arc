package arc.samples

import arc.profiler.TimingSeries
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class TimingSeriesTest {

    @Test
    fun appendInvalidatesSortedRange() {
        val series = TimingSeries(3)
        series.add(8L)
        series.add(4L)
        assertEquals(4L, series.percentile(50))

        series.add(1L)
        assertEquals(1L, series.percentile(1))
        assertEquals(8L, series.percentile(100))
    }

    @Test
    fun nearestRankIsOneBased() {
        val series = TimingSeries(100)
        assertFailsWith<IllegalArgumentException> { series.percentile(50) }
        for (i in 100L downTo 1L) {
            series.add(i)
        }
        assertEquals(50L, series.percentile(50))
        assertEquals(95L, series.percentile(95))
        assertEquals(99L, series.percentile(99))
        assertFailsWith<IllegalArgumentException> { series.add(101L) }
    }
}
