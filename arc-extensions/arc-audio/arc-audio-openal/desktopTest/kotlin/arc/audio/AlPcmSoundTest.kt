package arc.audio

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AlPcmSoundTest : AlSoundFixture() {

    @Suppress("MagicNumber") // 100 ms of interleaved audio at 8 kHz.
    @Test
    fun uploadsReusablePcmFrames() {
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
    fun rejectsInvalidPcmFrames() {
        assertFailsWith<IllegalArgumentException> { engine.createPcm16(shortArrayOf(0), 0) }
        assertFailsWith<IllegalArgumentException> { engine.createPcm16(ShortArray(0), 1) }
        assertFailsWith<IllegalArgumentException> { engine.createPcm16(shortArrayOf(0), 1, PcmLayout.STEREO) }
        assertTrue(engine.playing.isEmpty())
        engine.stop()
        assertTrue(engine.supportsPcm16)
        assertFailsWith<IllegalStateException> { engine.createPcm16(shortArrayOf(0), 1) }
    }

    @Test
    fun reportsSupportedDecoders() {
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
    fun convertsAlternateSampleWidths() {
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
}
