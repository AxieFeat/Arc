package arc.audio

import com.sun.management.ThreadMXBean
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import org.lwjgl.openal.AL10.AL_NO_ERROR
import org.lwjgl.openal.AL10.alGetError
import org.lwjgl.system.MemoryStack
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Measures CPU heap allocation for completed native state reads, not mixer latency or audio-device memory. */
@EnabledIfSystemProperty(named = "arc.tests.audioAllocations", matches = "true")
class AlSourcePollAllocationTest : AlSoundFixture() {

    @Test
    fun pollsWithoutPerVoiceViews() {
        val meter = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
        assumeTrue(meter != null && meter.isThreadAllocatedMemorySupported)
        val enabled = meter.isThreadAllocatedMemoryEnabled
        try {
            meter.isThreadAllocatedMemoryEnabled = true
            engine.createPcm16(shortArrayOf(1, -1), SAMPLE_RATE).use { voice ->
                synchronized(engine) {
                    voice.play(volume = 0f, loop = true)
                    val monitored = voice as AlSound
                    val pointer = MemoryStack.stackGet().pointer
                    repeat(WARMUP) { check(monitored.completion() == null) }
                    val bytes = measure(meter, monitored)
                    assertEquals(pointer, MemoryStack.stackGet().pointer)
                    assertEquals(AL_NO_ERROR, alGetError())
                    println("OpenAL: $bytes JVM heap bytes for $SAMPLES real playing-source state queries")
                    assertTrue(bytes <= SAMPLES.toLong() * MAX_HEAP_PER_POLL, "Unexpected per-source state wrappers: $bytes bytes")
                }
            }
        } finally {
            meter.isThreadAllocatedMemoryEnabled = enabled
        }
    }

    private fun measure(meter: ThreadMXBean, sound: AlSound): Long {
        var minimum = Long.MAX_VALUE
        repeat(TRIALS) {
            val before = meter.currentThreadAllocatedBytes
            repeat(SAMPLES) { check(sound.completion() == null) }
            minimum = minOf(minimum, meter.currentThreadAllocatedBytes - before)
        }
        return minimum
    }

    private companion object {

        const val SAMPLE_RATE = 8000
        const val WARMUP = 16_384
        const val SAMPLES = 65_536
        const val TRIALS = 3
        const val MAX_HEAP_PER_POLL = 8
    }
}
