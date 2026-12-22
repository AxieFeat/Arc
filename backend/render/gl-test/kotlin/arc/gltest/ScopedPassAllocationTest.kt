package arc.gltest

import com.sun.management.ThreadMXBean
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.lang.management.ManagementFactory

/** Reports JVM heap allocation per scoped pass, not GPU memory or frame rate. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
@EnabledIfSystemProperty(named = "arc.tests.passAllocations", matches = "true")
class ScopedPassAllocationTest {

    @Test
    fun measuresScopedPassStorage() = withPassContext {
        val meter = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
        assumeTrue(meter != null && meter.isThreadAllocatedMemorySupported) { "Thread allocation counters are unavailable" }
        val enabled = meter.isThreadAllocatedMemoryEnabled
        meter.isThreadAllocatedMemoryEnabled = true
        try {
            val empty = measure(meter, emptySet())
            val three = measure(meter, setOf(0, 1, 2))
            val full = measure(meter, null)
            val slots = NativeGl.glGetInteger(NativeGl.GL_MAX_UNIFORM_BUFFER_BINDINGS)
            val units = NativeGl.glGetInteger(NativeGl.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS)
            println("Scoped pass heap bytes: active=$empty, three=$three, all=$full ($slots indexed buffer slots, $units texture units)")
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            meter.isThreadAllocatedMemoryEnabled = enabled
        }
    }

    private fun measure(meter: ThreadMXBean, units: Set<Int>?): Long {
        repeat(WARMUP) { NativeContext.beginScopedPass(units).close() }
        var lowest = Long.MAX_VALUE
        repeat(TRIALS) {
            val before = meter.currentThreadAllocatedBytes
            repeat(SAMPLES) { NativeContext.beginScopedPass(units).close() }
            lowest = minOf(lowest, meter.currentThreadAllocatedBytes - before)
        }
        return lowest / SAMPLES
    }

    private companion object {

        const val WARMUP = 1_024
        const val SAMPLES = 512
        const val TRIALS = 3
    }
}
