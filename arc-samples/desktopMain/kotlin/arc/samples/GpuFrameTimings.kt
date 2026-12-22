package arc.samples

import arc.graphics.GpuTimer
import arc.profiler.TimingSeries

/** Independently owns one profile run. A slow GPU can leave entries pending without stalling CPU measurement. */
internal class GpuFrameTimings(private val timer: GpuTimer, count: Int) : AutoCloseable {

    val times = TimingSeries(count)
    var submitted = 0
        private set

    fun begin(): Boolean = timer.begin()

    fun end() {
        timer.end()
        submitted++
    }

    fun collect() {
        while (times.size < submitted) {
            val value = timer.poll() ?: return
            times.add(value)
        }
    }

    override fun close() {
        timer.cleanup()
    }
}
