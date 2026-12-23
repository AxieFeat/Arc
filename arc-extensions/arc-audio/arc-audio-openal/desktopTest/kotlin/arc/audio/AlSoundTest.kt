package arc.audio

import korlibs.math.geom.Vector3F
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AlSoundTest : AlSoundFixture() {

    @Test
    fun completesOnceAndIgnoresPause() {
        val completions = AtomicInteger()
        val ended = CountDownLatch(1)
        SoundLoader.WAV.load(silence()).use { sound ->
            sound.play(volume = 0f, loop = true) { completions.incrementAndGet() }
            engine.pauseAll()
            assertTrue(sound.isPaused)
            assertFalse(sound.isPlaying)
            assertTrue(engine.playing.isEmpty())

            sound.play(loop = false) {
                completions.incrementAndGet()
                ended.countDown()
            }
            assertTrue(ended.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            assertFalse(sound.isPaused)
            assertFalse(sound.isPlaying)
            assertEquals(1, completions.get())
        }
    }

    @Test
    fun stopsPausedSoundsAndReleasesStaleSources() {
        val sound = SoundLoader.WAV.load(silence())
        sound.play(volume = 0f, loop = true)
        engine.pause(sound)
        engine.stopAll()
        assertFalse(sound.isPaused)
        assertFalse(sound.isPlaying)

        engine.play(sound)
        assertTrue(sound in engine.playing)
        engine.stop()
        assertTrue(engine.playing.isEmpty())

        engine.start()
        assertFailsWith<IllegalStateException> { sound.play() }
        sound.close()
        sound.close()
        SoundLoader.WAV.load(silence()).use { replacement ->
            assertFailsWith<IllegalArgumentException> { replacement.pitch = 0f }
            replacement.play(volume = 0f, loop = true)
            assertTrue(replacement.isPlaying)
        }
        assertTrue(engine.playing.isEmpty())
    }

    @Test
    fun invalidReplayPreservesSource() {
        SoundLoader.WAV.load(silence()).use { sound ->
            sound.play(volume = 1f, pitch = 2f, loop = true)
            assertFailsWith<IllegalArgumentException> { sound.play(volume = 0f, pitch = 0f, loop = false) }
            assertFailsWith<IllegalArgumentException> { sound.play(volume = 0f, pitch = 1f, position = Vector3F(Float.NaN, 0f, 0f)) }
            assertEquals(1f, sound.volume)
            assertEquals(2f, sound.pitch)
            assertTrue(sound.isLoop)
            assertTrue(sound in engine.playing)
        }
    }

    @Test
    fun cancelsPendingCompletion() {
        val ended = AtomicInteger()
        val sound = SoundLoader.WAV.load(silence()) as AlSound
        sound.use {
            val replaced = captureCompletion(sound) { ended.incrementAndGet() }
            sound.play(volume = 0f, loop = true)
            replaced()
            assertTrue(sound in engine.playing)

            val stopped = captureCompletion(sound) { ended.incrementAndGet() }
            sound.stop()
            stopped()

            val closed = captureCompletion(sound) { ended.incrementAndGet() }
            sound.close()
            closed()
        }
        assertEquals(0, ended.get())
        assertTrue(engine.playing.isEmpty())
    }

    private fun captureCompletion(sound: AlSound, action: Sound.() -> Unit): () -> Unit {
        // Hold the same lock as the monitor so the test observes the exact pre-dispatch interval.
        synchronized(engine) {
            sound.play(volume = 0f, loop = false, end = action)
            val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS)
            while (System.nanoTime() < deadline) {
                val callback = sound.completion()
                if (callback != null) return callback
                Thread.sleep(1)
            }
        }
        error("OpenAL did not complete playback")
    }

    @Test
    fun rejectsTruncatedDataWithoutLeavingAnActiveSource() {
        val wav = silence()
        assertFailsWith<IllegalArgumentException> { SoundLoader.WAV.load(wav.copyOf(wav.size - 1)) }
        assertFailsWith<IllegalArgumentException> { SoundLoader.OGG.load(wav) }
        assertTrue(engine.playing.isEmpty())
    }
}
