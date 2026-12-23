package arc.audio

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertTrue

class AlPauseCompletionTest : AlSoundFixture() {

    @Test
    fun completesInsteadOfPausing() {
        val ended = CountDownLatch(1)
        val thread = AtomicReference<Thread>()
        engine.createPcm16(shortArrayOf(0), SAMPLE_RATE).use { voice ->
            synchronized(engine) {
                voice.play(volume = 0f) {
                    thread.set(Thread.currentThread())
                    ended.countDown()
                }
                waitForMixer()
                voice.pause()
                assertFalse(voice.isPlaying || voice.isPaused)
                assertFalse(voice in engine.playing)
                assertEquals(1L, ended.count)
            }
            assertTrue(ended.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            assertNotSame(Thread.currentThread(), thread.get())
        }
    }

    @Test
    fun cancelsLateCompletionOnReplay() {
        val cancelled = AtomicInteger()
        val dispatched = CountDownLatch(1)
        engine.createPcm16(shortArrayOf(0), SAMPLE_RATE).use { voice ->
            synchronized(engine) {
                voice.play(volume = 0f) { cancelled.incrementAndGet() }
                waitForMixer()
                voice.pause()
                voice.play(volume = 0f, loop = true)
            }
            engine.createPcm16(shortArrayOf(0), SAMPLE_RATE).use { marker ->
                marker.play(volume = 0f) { dispatched.countDown() }
                assertTrue(dispatched.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            }
            assertEquals(0, cancelled.get())
            assertTrue(voice.isPlaying)
        }
    }

    private fun waitForMixer() {
        // The much longer sentinel starts after the one-frame target. Both advance on the real mixer,
        // while the outer engine lock stops the monitor from claiming either completion first.
        SoundLoader.WAV.load(silence()).use { sentinel ->
            sentinel.play(volume = 0f)
            val monitored = sentinel as AlSound
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS)
            while (System.nanoTime() < deadline) {
                if (monitored.completion() != null) return
                Thread.sleep(1)
            }
            error("OpenAL did not finish the sentinel")
        }
    }

    private companion object {

        const val SAMPLE_RATE = 8000
    }
}
