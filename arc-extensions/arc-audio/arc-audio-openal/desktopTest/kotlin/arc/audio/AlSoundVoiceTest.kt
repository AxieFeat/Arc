package arc.audio

import korlibs.math.geom.Vector3F
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AlSoundVoiceTest : AlSoundFixture() {

    @Test
    fun keepsVoicesIndependent() {
        SoundLoader.WAV.load(silence()).use { original ->
            assertTrue(original.supportsIndependentVoices)
            original.play(volume = 0f, pitch = 2f, position = Vector3F(2f, 0f, 0f), loop = true)
            original.createVoice().use { voice ->
                assertFalse(voice.isPlaying || voice.isPaused || voice.isLoop)
                assertEquals(1f, voice.volume)
                assertEquals(1f, voice.pitch)
                assertEquals(Vector3F.ZERO, voice.position)
                voice.play(loop = true)
                original.pause()
                assertTrue(original.isPaused && voice.isPlaying)
                original.close()
                assertFailsWith<IllegalStateException> { original.createVoice() }
                assertEquals(setOf(voice), engine.playing)

                voice.createVoice().use { next ->
                    val ended = CountDownLatch(1)
                    next.play(volume = 0f) { ended.countDown() }
                    assertTrue(ended.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    assertFalse(next.isPlaying)
                    assertTrue(voice.isPlaying)
                }
                voice.stop()
                voice.play()
                assertTrue(voice.isPlaying)
            }
        }
        assertTrue(engine.playing.isEmpty())
    }

    @Test
    fun closesAllPcmVoicesWithEngine() {
        val original = engine.createPcm16(shortArrayOf(1, -1), SAMPLE_RATE)
        val voices = List(4) { original.createVoice() }
        original.close()
        for (voice in voices) {
            voice.play(volume = 0f, loop = true)
        }
        assertEquals(voices.toSet(), engine.playing)
        engine.stop()
        engine.start()
        engine.createPcm16(shortArrayOf(1, -1), SAMPLE_RATE).use { current ->
            current.play(volume = 0f, loop = true)
            for (voice in voices) {
                assertFalse(voice.isPlaying || voice.isPaused)
                assertFailsWith<IllegalStateException> { voice.createVoice() }
                assertFailsWith<IllegalStateException> { voice.play() }
                voice.close()
            }
            assertEquals(setOf(current), engine.playing)
        }
    }

    private companion object {

        const val SAMPLE_RATE = 8000
    }
}
