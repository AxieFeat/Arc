package arc.audio.format

import arc.audio.AlSound
import arc.audio.Sound
import arc.audio.SoundFormat
import org.lwjgl.openal.AL10.AL_FORMAT_MONO16
import org.lwjgl.openal.AL10.AL_FORMAT_STEREO16
import org.lwjgl.system.MemoryUtil
import java.io.ByteArrayInputStream
import java.nio.ByteOrder
import java.nio.channels.Channels
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem

internal object WavSoundLoader : AbstractSoundLoader(SoundFormat.WAV) {

    private val nativeBigEndian = ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN

    override fun load(bytes: ByteArray): Sound {
        val description = AudioSystem.getAudioFileFormat(ByteArrayInputStream(bytes))
        require(description.type == AudioFileFormat.Type.WAVE) { "Expected a WAV file" }

        AudioSystem.getAudioInputStream(ByteArrayInputStream(bytes)).use { input ->
            val source = input.format
            val channels = source.channels
            val rate = source.sampleRate
            require(channels in 1..2 && source.frameSize > 0) { "Expected mono or stereo WAV frames" }
            require(rate >= 1f && rate.toDouble() <= Int.MAX_VALUE) { "Invalid WAV sample rate" }
            require(source.encoding == AudioFormat.Encoding.PCM_SIGNED || source.encoding == AudioFormat.Encoding.PCM_UNSIGNED ||
                    source.encoding == AudioFormat.Encoding.PCM_FLOAT) { "Expected uncompressed PCM WAV audio" }

            val frames = input.frameLength
            val frameBytes = channels * Short.SIZE_BYTES
            require(frames in 1..(bytes.size / source.frameSize).toLong() && frames <= Int.MAX_VALUE / frameBytes) { "Invalid WAV length" }
            val byteCount = (frames * frameBytes).toInt()
            val layout = if (channels == 1) AL_FORMAT_MONO16 else AL_FORMAT_STEREO16
            val target = AudioFormat(AudioFormat.Encoding.PCM_SIGNED, rate, Short.SIZE_BITS, channels, frameBytes, rate, nativeBigEndian)
            if (source.matches(target)) return upload(input, byteCount, layout, rate.toInt())

            require(AudioSystem.isConversionSupported(target, source)) { "No signed 16-bit PCM conversion for $source" }
            AudioSystem.getAudioInputStream(target, input).use { decoded ->
                return upload(decoded, byteCount, layout, rate.toInt())
            }
        }
    }

    private fun upload(input: AudioInputStream, byteCount: Int, layout: Int, sampleRate: Int): Sound {
        val pcm = MemoryUtil.memAlloc(byteCount)
        try {
            // The channel copies in bounded chunks rather than allocating another whole PCM array.
            val channel = Channels.newChannel(input)
            while (pcm.hasRemaining()) {
                require(channel.read(pcm) > 0) { "Incomplete WAV data" }
            }
            pcm.flip()

            return AlSound(pcm.order(ByteOrder.nativeOrder()).asShortBuffer(), layout, sampleRate)
        } finally {
            MemoryUtil.memFree(pcm)
        }
    }
}
