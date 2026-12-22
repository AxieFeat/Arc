package arc.audio

import arc.ArcObjectProvider
import korlibs.math.geom.Vector3F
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
    fun rejectsInvalidReplayBeforeChangingAnActiveSource() {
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
    fun restartingOrStoppingCancelsAnUndeliveredCompletion() {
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

    @Suppress("MagicNumber") // 100 ms of interleaved audio at 8 kHz.
    @Test
    fun uploadsCompletePcmFramesFromReusableArrays() {
        assertTrue(engine.supportsPcm16)
        for (layout in PcmLayout.entries) {
            val samples = ShortArray(800 * layout.channels) { index -> if (index % 2 == 0) Short.MIN_VALUE else Short.MAX_VALUE }
            engine.createPcm16(samples, 8000, layout).use { sound ->
                samples.fill(0)
                val completed = CountDownLatch(1)
                sound.play(volume = 0f) { completed.countDown() }
                assertTrue(completed.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                assertFalse(sound.isPlaying)
            }
        }
        assertTrue(engine.playing.isEmpty())
    }

    @Test
    fun rejectsInvalidPcmBeforeAllocatingSources() {
        assertFailsWith<IllegalArgumentException> { engine.createPcm16(shortArrayOf(0), 0) }
        assertFailsWith<IllegalArgumentException> { engine.createPcm16(ShortArray(0), 1) }
        assertFailsWith<IllegalArgumentException> { engine.createPcm16(shortArrayOf(0), 1, PcmLayout.STEREO) }
        assertTrue(engine.playing.isEmpty())
        engine.stop()
        assertTrue(engine.supportsPcm16)
        assertFailsWith<IllegalStateException> { engine.createPcm16(shortArrayOf(0), 1) }
    }

    @Test
    fun reportsDecoderSupportBeforeAnyPlayback() {
        assertTrue(SoundLoader.WAV.isSupported)
        assertTrue(SoundLoader.OGG.isSupported)
        for (format in listOf(SoundFormat.MP3, SoundFormat.FLAC)) {
            val unsupported = SoundLoader.of(format)
            assertFalse(unsupported.isSupported)
            assertEquals(format, unsupported.format)
            assertFailsWith<UnsupportedOperationException> { unsupported.load(ByteArray(0)) }
        }
        assertTrue(engine.playing.isEmpty())
    }

    @Suppress("MagicNumber") // Sample widths exercised by the JDK PCM converter.
    @Test
    fun convertsUnsigned8BitAndSigned24BitPcm() {
        for (bits in listOf(8, 24)) {
            for (channels in 1..2) {
                val wav = silence(bits, channels)
                SoundLoader.WAV.load(wav).use { sound ->
                    sound.play(volume = 0f, loop = true)
                    assertTrue(sound in engine.playing)
                }
                assertFailsWith<IllegalArgumentException> { SoundLoader.WAV.load(wav.copyOf(wav.size - 1)) }
            }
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

    @Suppress("MagicNumber") // The fixture uses the standard 44-byte PCM header and 100 ms of silence at 8 kHz.
    private fun silence(bits: Int = 16, channels: Int = 1): ByteArray {
        val frameSize = bits / Byte.SIZE_BITS * channels
        val byteCount = 800 * frameSize
        val data = ByteBuffer.allocate(44 + byteCount).order(ByteOrder.LITTLE_ENDIAN)
        data.put("RIFF".toByteArray()).putInt(data.capacity() - 8)
        data.put("WAVEfmt ".toByteArray()).putInt(16)
        data.putShort(1).putShort(channels.toShort()).putInt(8000).putInt(8000 * frameSize)
        data.putShort(frameSize.toShort()).putShort(bits.toShort())
        data.put("data".toByteArray()).putInt(byteCount)
        if (bits == Byte.SIZE_BITS) {
            // Unsigned PCM silence is at the midpoint, not zero.
            repeat(byteCount) { data.put(128.toByte()) }
        }

        return data.array()
    }

    companion object {

        private const val TIMEOUT_SECONDS = 3L
    }
}
