package arc.audio

import arc.ArcObjectProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AlSoundTest {

    private val engine = AlSoundEngine

    @BeforeTest
    fun open() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        AlAudioExtension.bootstrap(ArcObjectProvider)
        assertTrue(SoundEngine.find() === engine)
        engine.start()
    }

    @AfterTest
    fun close() {
        engine.stop()
    }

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
    fun rejectsTruncatedDataWithoutLeavingAnActiveSource() {
        val wav = silence()
        assertFailsWith<IllegalArgumentException> { SoundLoader.WAV.load(wav.copyOf(wav.size - 1)) }
        assertFailsWith<IllegalArgumentException> { SoundLoader.OGG.load(wav) }
        assertTrue(engine.playing.isEmpty())
    }

    @Suppress("MagicNumber") // The fixture uses the standard 44-byte PCM header and one mono channel.
    private fun silence(): ByteArray {
        val data = ByteBuffer.allocate(44 + 1600).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(data.capacity() - 8)
        data.put("WAVEfmt ".toByteArray()).putInt(16)
        data.putShort(1).putShort(1).putInt(8000).putInt(16000)
        data.putShort(2).putShort(16)
        data.put("data".toByteArray()).putInt(1600)

        return data.array()
    }

    companion object {

        private const val TIMEOUT_SECONDS = 3L
    }
}
