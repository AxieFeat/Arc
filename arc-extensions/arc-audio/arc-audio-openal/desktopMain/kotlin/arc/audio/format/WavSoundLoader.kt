package arc.audio.format

import arc.audio.AlSound
import arc.audio.Sound
import arc.audio.SoundFormat
import org.lwjgl.openal.AL10.AL_FORMAT_MONO16
import org.lwjgl.openal.AL10.AL_FORMAT_STEREO16
import org.lwjgl.system.MemoryUtil
import java.io.ByteArrayInputStream
import java.nio.ByteOrder
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem

internal object WavSoundLoader : AbstractSoundLoader(SoundFormat.WAV) {

    override fun load(bytes: ByteArray): Sound {
        val description = AudioSystem.getAudioFileFormat(ByteArrayInputStream(bytes))
        require(description.type == AudioFileFormat.Type.WAVE) { "Expected a WAV file" }

        AudioSystem.getAudioInputStream(ByteArrayInputStream(bytes)).use { input ->
            val format = input.format
            require(format.encoding == AudioFormat.Encoding.PCM_SIGNED && format.sampleSizeInBits == Short.SIZE_BITS && !format.isBigEndian)
            require(format.channels in 1..2 && format.frameSize == format.channels * Short.SIZE_BYTES)
            require(format.sampleRate.isFinite() && format.sampleRate >= 1f)
            require(input.frameLength in 1..(bytes.size / format.frameSize).toLong()) { "Invalid WAV length" }

            val data = input.readNBytes(input.frameLength.toInt() * format.frameSize)
            require(data.size.toLong() == input.frameLength * format.frameSize) { "Incomplete WAV data" }

            val pcm = MemoryUtil.memAllocShort(data.size / Short.SIZE_BYTES)
            try {
                pcm.put(java.nio.ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()).flip()
                val layout = if (format.channels == 1) AL_FORMAT_MONO16 else AL_FORMAT_STEREO16

                return AlSound(pcm, layout, format.sampleRate.toInt())
            } finally {
                MemoryUtil.memFree(pcm)
            }
        }
    }
}
