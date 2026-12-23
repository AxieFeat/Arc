package arc.demo.screen

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.microseconds
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class FrameTimingTest {

    @Test
    fun excludesLoadingAndKeepsSubMillisecondMovement() {
        val timing = FrameTiming()
        val loaded = 3.seconds
        timing.begin(loaded)
        assertEquals(0f, timing.delta)
        assertEquals(0, timing.fps)

        timing.begin(loaded + 250.microseconds)
        assertEquals(0.00025f, timing.delta)
    }

    @Test
    fun countsOnlyCompletedIntervalsAndUsesElapsedTime() {
        val timing = FrameTiming()
        timing.begin(Duration.ZERO)
        timing.begin(500.milliseconds)
        assertEquals(0, timing.fps)

        timing.begin(1.seconds)
        assertEquals(2, timing.fps)

        timing.begin(1400.milliseconds)
        timing.begin(1800.milliseconds)
        timing.begin(2500.milliseconds)
        assertEquals(2, timing.fps)
        assertEquals(0.7f, timing.delta)
    }

    @Test
    fun resumingStartsANewSampleWithoutMovingThePlayer() {
        val timing = FrameTiming()
        timing.begin(Duration.ZERO)
        timing.begin(1.seconds)
        timing.begin(1500.milliseconds)
        timing.reset()
        timing.begin(90.seconds)
        assertEquals(0f, timing.delta)
        assertEquals(0, timing.fps)

        timing.begin(91.seconds)
        assertEquals(1f, timing.delta)
        assertEquals(1, timing.fps)
    }
}
