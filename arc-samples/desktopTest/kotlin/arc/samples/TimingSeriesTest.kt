package arc.samples

import arc.profiler.TimingSeries
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Suppress("MagicNumber")
class TimingSeriesTest {

    @Test
    fun nearestRankIsOneBased() {
        val series = TimingSeries(100)
        assertFailsWith<IllegalArgumentException> { series.percentile(50) }
        for (i in 100L downTo 1L) series.add(i)
        assertEquals(50L, series.percentile(50))
        assertEquals(95L, series.percentile(95))
        assertEquals(99L, series.percentile(99))
        assertFailsWith<IllegalArgumentException> { series.add(101L) }
    }
}
