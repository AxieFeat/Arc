package arc.samples

import arc.profiler.TimingSeries
import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory

/** Exclude warmup, presentation and readback. Collect GPU intervals as frame slots retire. */
@Suppress("MagicNumber")
internal fun GeometrySample.profileFrames(name: String, draw: () -> Unit): Int {
    val benchmark = java.lang.Boolean.getBoolean("arc.sample.benchmark")
    val warmup = if (benchmark) 120 else 3
    val count = if (benchmark) 600 else 12
    val repeats = if (benchmark) 3 else 1
    val timer = if (device.capabilities.timestamps) own(device.createGpuTimer(16)) else null
    repeat(repeats) { run ->
        val cpu = RecordingCost(count)
        val gpu = TimingSeries(count)
        repeat(warmup + count + 4) { step ->
            val measured = step in warmup until warmup + count
            context.beginFrame()
            try {
                timer?.poll()?.let(gpu::add)
                if (measured) {
                    if (timer != null) check(timer.begin())
                    cpu.measure(draw)
                    timer?.end()
                } else if (step < warmup) {
                    draw()
                }
            } finally {
                context.endFrame()
            }
        }
        check(cpu.times.size == count && (timer == null || gpu.size == count))
        cpu.bytesPerFrame?.let { report["$name.$run.cpu.allocatedBytesPerFrame"] = it.toString() }
        for (p in listOf(50, 95, 99)) {
            report["$name.$run.cpu.p$p.ns"] = cpu.times.percentile(p).toString()
            if (timer != null) report["$name.$run.gpu.p$p.ns"] = gpu.percentile(p).toString()
        }
    }
    return repeats * (warmup + count)
}

private class RecordingCost(count: Int) {

    private val heap = (ManagementFactory.getThreadMXBean() as? ThreadMXBean)?.takeIf {
        it.isThreadAllocatedMemorySupported && it.isThreadAllocatedMemoryEnabled
    }
    private var allocated = 0L

    val times = TimingSeries(count)
    val bytesPerFrame get() = if (heap == null || times.size == 0) null else allocated / times.size

    fun measure(draw: () -> Unit) {
        val before = heap?.currentThreadAllocatedBytes ?: 0L
        val start = System.nanoTime()
        draw()
        times.add(System.nanoTime() - start)
        if (heap != null) allocated += heap.currentThreadAllocatedBytes - before
    }
}

internal fun GeometrySample.measureGraph(name: String, draw: () -> Unit) {
    if (java.lang.Boolean.getBoolean("arc.sample.benchmark")) profileFrames(name, draw)
}
