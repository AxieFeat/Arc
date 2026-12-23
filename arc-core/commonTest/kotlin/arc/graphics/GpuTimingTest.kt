package arc.graphics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

internal class GpuTimingTest {

    @Test
    fun returnsValueAndEndsInterval() {
        val timer = RecordingTimer()
        val expected = 42
        assertEquals(expected, timer.measure {
            assertEquals(1, timer.starts)
            assertEquals(0, timer.ends)
            expected
        })
        assertEquals(1, timer.ends)
    }

    @Test
    fun runsWhenTimerIsFull() {
        val timer = RecordingTimer(available = false)
        var calls = 0
        timer.measure { calls++ }
        assertEquals(1, calls)
        assertEquals(1, timer.starts)
        assertEquals(0, timer.ends)
    }

    @Test
    fun preservesRenderingFailure() {
        val primary = IllegalStateException("Rendering failed")
        val secondary = IllegalArgumentException("Timer failed")
        val timer = RecordingTimer(endFailure = secondary)
        val actual = assertFailsWith<IllegalStateException> {
            timer.measure { throw primary }
        }
        assertSame(primary, actual)
        assertEquals(listOf(secondary), actual.suppressedExceptions)
        assertEquals(1, timer.ends)
    }

    @Test
    fun repeatedThrowableIsSafe() {
        val failure = IllegalStateException("Context lost")
        val timer = RecordingTimer(endFailure = failure)
        val actual = assertFailsWith<IllegalStateException> {
            timer.measure { throw failure }
        }
        assertSame(failure, actual)
        assertEquals(emptyList(), actual.suppressedExceptions)
    }

    @Test
    fun exposesTimerEndFailure() {
        val failure = IllegalArgumentException("Timer failed")
        val timer = RecordingTimer(endFailure = failure)
        assertSame(failure, assertFailsWith<IllegalArgumentException> { timer.measure { Unit } })
        assertEquals(1, timer.ends)
    }

    private class RecordingTimer(
        val available: Boolean = true,
        val endFailure: Throwable? = null
    ) : GpuTimer {

        var starts = 0
        var ends = 0

        override fun begin(): Boolean {
            starts++
            return available
        }

        override fun end() {
            ends++
            endFailure?.let { throw it }
        }

        override fun poll(): Long? = null

        override fun cleanup() {
            // No native resources.
        }
    }
}
