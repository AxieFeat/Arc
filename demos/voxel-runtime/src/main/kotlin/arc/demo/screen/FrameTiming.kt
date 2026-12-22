package arc.demo.screen

import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.DurationUnit

/** Counts complete intervals between frame starts. Loading and suspended time are excluded. */
internal class FrameTiming {

    private var running = false
    private var previous = Duration.ZERO
    private var sampleStart = Duration.ZERO
    private var intervals = 0

    var delta = 0f
        private set

    var fps = 0
        private set

    fun begin(now: Duration) {
        if (!running) {
            running = true
            previous = now
            sampleStart = now
            return
        }

        delta = (now - previous).toDouble(DurationUnit.SECONDS).toFloat()
        previous = now
        intervals++

        val elapsed = now - sampleStart
        if (elapsed >= 1.seconds) {
            fps = (intervals / elapsed.toDouble(DurationUnit.SECONDS)).roundToInt()
            sampleStart = now
            intervals = 0
        }
    }

    fun reset() {
        running = false
        intervals = 0
        delta = 0f
        fps = 0
    }
}
