package arc.audio

import arc.ArcObjectProvider
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertTrue

abstract class AlSoundFixture {

    protected val engine: SoundEngine = AlSoundEngine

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

    @Suppress("MagicNumber") // The fixture uses the standard 44-byte PCM header and 100 ms of silence at 8 kHz.
    protected fun silence(bits: Int = 16, channels: Int = 1): ByteArray {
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

        protected const val TIMEOUT_SECONDS = 3L
    }
}
