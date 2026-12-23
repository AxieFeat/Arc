package arc.samples

import arc.graphics.GpuTimer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GpuFrameTimingsTest {

    @Test
    fun keepsSlowGpuNonblocking() {
        val timer = DelayedTimer()
        GpuFrameTimings(timer, 4).use { run ->
            assertTrue(run.begin())
            run.end()
            assertTrue(run.begin())
            run.end()
            assertFalse(run.begin())
            run.collect()
            assertEquals(1, timer.polls)
            assertEquals(2, run.submitted)
            assertEquals(0, run.times.size)

            timer.ready = true
            run.collect()
            assertEquals(2, run.times.size)
            assertEquals(3, timer.polls)
            run.collect()
            assertEquals(3, timer.polls)
        }
        assertTrue(timer.closed)
    }

    private class DelayedTimer : GpuTimer {

        var ready = false
        var polls = 0
        var closed = false
        private var size = 0

        override fun begin(): Boolean = size < 2

        override fun end() {
            size++
        }

        override fun poll(): Long? {
            polls++
            if (!ready || size == 0) return null
            size--
            return polls.toLong()
        }

        override fun cleanup() {
            closed = true
        }
    }
}
