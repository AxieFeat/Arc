package arc.samples

import arc.profiler.TimingSeries
import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory

internal class RecordingCost(count: Int) {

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
