package arc.gltest

import arc.ArcObjectProvider
import arc.graphics.GpuTimer
import com.sun.management.ThreadMXBean
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import org.lwjgl.opengl.GL33C as GL
import java.lang.management.ManagementFactory

/** Opt-in warmed HotSpot probe: retained Long results may box, but polling must not allocate NIO buffer views. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
@EnabledIfSystemProperty(named = "arc.tests.timerAllocations", matches = "true")
class GlTimerAllocationTest {

    @Test
    fun boundsReadyPollAllocation() = withPbuffer {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        val meter = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
        assumeTrue(meter != null && meter.isThreadAllocatedMemorySupported)
        val enabled = meter.isThreadAllocatedMemoryEnabled
        val device = NativeContext.device
        try {
            assumeTrue(device.capabilities.timestamps)
            meter.isThreadAllocatedMemoryEnabled = true
            val results = arrayOfNulls<Long>(SAMPLES)
            device.createGpuTimer(SAMPLES).use { timer ->
                repeat(WARMUP) { readyBytes(timer, meter, results) }
                var lowest = Long.MAX_VALUE
                repeat(TRIALS) { lowest = minOf(lowest, readyBytes(timer, meter, results)) }
                println("Warmed GPU timer: $lowest JVM heap bytes for $SAMPLES retained ready intervals")
                assertTrue(lowest <= SAMPLES.toLong() * BYTES_PER_RESULT) { "Ready timestamp polling allocated $lowest bytes" }
            }
            assertEquals(GL.GL_NO_ERROR, GL.glGetError())
        } finally {
            meter.isThreadAllocatedMemoryEnabled = enabled
            NativeContext.releaseDevice()
        }
    }

    private fun readyBytes(timer: GpuTimer, meter: ThreadMXBean, results: Array<Long?>): Long {
        repeat(results.size) {
            check(timer.begin())
            GL.glClear(GL.GL_COLOR_BUFFER_BIT)
            timer.end()
        }
        GL.glFinish() // Submit and complete the batch outside the measured CPU region.
        val before = meter.currentThreadAllocatedBytes
        for (index in results.indices) {
            results[index] = timer.poll()
        }
        val bytes = meter.currentThreadAllocatedBytes - before
        check(results.all { it != null && it >= 0L })
        return bytes
    }

    private companion object {

        const val SAMPLES = 1024
        const val WARMUP = 9
        const val TRIALS = 5
        const val BYTES_PER_RESULT = 32
    }
}
