package arc.audio

import org.lwjgl.openal.AL10.AL_NO_ERROR
import org.lwjgl.openal.AL10.alDeleteSources
import org.lwjgl.openal.AL10.alGenSources
import org.lwjgl.openal.AL10.alGetError
import org.lwjgl.openal.ALC10.alcGetContextsDevice
import org.lwjgl.openal.ALC10.alcGetCurrentContext
import org.lwjgl.openal.ALC10.alcGetInteger
import org.lwjgl.openal.ALC11.ALC_MONO_SOURCES
import org.lwjgl.openal.ALC11.ALC_STEREO_SOURCES
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AlSourceLifetimeTest : AlSoundFixture() {

    @Test
    fun loadsAndReusesIdleSounds() {
        withOneFreeSource {
            SoundLoader.WAV.load(silence()).use { first ->
                engine.createPcm16(shortArrayOf(0), SAMPLE_RATE).use { second ->
                    first.volume = 0f
                    first.isLoop = true
                    second.pitch = 2f
                    first.play()
                    first.pause()
                    assertFailsWith<IllegalStateException> { second.play(pitch = 1f) }
                    assertTrue(first.isPaused)
                    assertFalse(second.isPlaying)
                    assertEquals(2f, second.pitch)
                    first.stop()
                    second.play(loop = true)
                    assertTrue(second in engine.playing)
                    second.close()
                    first.play()
                    assertTrue(first in engine.playing)
                }
            }
        }
        assertTrue(engine.playing.isEmpty())
    }

    @Test
    fun releasesSourceBeforeCompletion() {
        val ended = CountDownLatch(1)
        withOneFreeSource {
            SoundLoader.WAV.load(silence()).use { original ->
                SoundLoader.WAV.load(silence()).use { next ->
                    original.play(volume = 0f) {
                        next.play(volume = 0f, loop = true)
                        ended.countDown()
                    }
                    assertTrue(ended.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                    assertFalse(original.isPlaying)
                    assertTrue(next in engine.playing)
                }
            }
        }
        assertTrue(engine.playing.isEmpty())
    }

    private fun withOneFreeSource(action: () -> Unit) {
        val device = alcGetContextsDevice(alcGetCurrentContext())
        val sources = alcGetInteger(device, ALC_MONO_SOURCES) + alcGetInteger(device, ALC_STEREO_SOURCES)
        check(sources > 1)
        val borrowed = IntArray(sources - 1)
        alGenSources(borrowed)
        assertEquals(AL_NO_ERROR, alGetError())
        try {
            action()
        } finally {
            alDeleteSources(borrowed)
            assertEquals(AL_NO_ERROR, alGetError())
        }
    }

    private companion object {

        const val SAMPLE_RATE = 8000
    }
}
