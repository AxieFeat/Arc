package arc.gltest

import com.sun.management.ThreadMXBean
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.lang.management.ManagementFactory

/** Per-thread JVM heap allocation, not GPU memory or frame rate. Run explicitly on a warmed HotSpot VM. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
@EnabledIfSystemProperty(named = "arc.tests.vaoAllocations", matches = "true")
class VertexArrayAllocationTest {

    @Test
    fun boundsWarmDrawAllocation() = withPbuffer {
        val meter = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
        assumeTrue(meter != null && meter.isThreadAllocatedMemorySupported) { "Thread allocation counters are unavailable" }
        val enabled = meter.isThreadAllocatedMemoryEnabled
        meter.isThreadAllocatedMemoryEnabled = true
        try {
            VertexArrayScene().use { scene ->
                val commands = arrayOf(scene.command(0), scene.command(1), scene.command(0, true), scene.command(1, true))
                NativeGl.glEnable(NativeGl.GL_RASTERIZER_DISCARD)
                val cached = measure(meter) { scene.device.draw(commands[it and 3]) }
                val full = measure(meter) { scene.submit(it and 1, withIndex = it and 2 != 0) }
                println("Warmed alternating VAOs ($SAMPLES draws): prevalidated=$cached heap bytes, through Drawer=$full heap bytes")
                assertTrue(cached <= SAMPLES.toLong() * BYTES_PER_DRAW) { "VAO cache hits allocated $cached bytes for $SAMPLES draws" }
                assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
            }
        } finally {
            meter.isThreadAllocatedMemoryEnabled = enabled
        }
    }

    private inline fun measure(meter: ThreadMXBean, draw: (Int) -> Unit): Long {
        repeat(WARMUP, draw)
        NativeGl.glFinish()
        var lowest = Long.MAX_VALUE
        repeat(TRIALS) {
            val before = meter.currentThreadAllocatedBytes
            repeat(SAMPLES, draw)
            lowest = minOf(lowest, meter.currentThreadAllocatedBytes - before)
            NativeGl.glFinish()
        }
        return lowest
    }

    private companion object {

        const val WARMUP = 16_384
        const val SAMPLES = 4_096
        const val TRIALS = 5
        const val BYTES_PER_DRAW = 4
    }
}
