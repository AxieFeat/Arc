package arc.audio.format

import arc.audio.AlSound
import arc.audio.Sound
import arc.audio.SoundFormat
import org.lwjgl.openal.AL10.AL_FORMAT_MONO16
import org.lwjgl.openal.AL10.AL_FORMAT_STEREO16
import org.lwjgl.stb.STBVorbis
import org.lwjgl.stb.STBVorbisInfo
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil

internal object OggSoundLoader : AbstractSoundLoader(SoundFormat.OGG) {

    override fun load(bytes: ByteArray): Sound {
        require(bytes.isNotEmpty())
        val encoded = MemoryUtil.memAlloc(bytes.size)
        try {
            encoded.put(bytes).flip()
            MemoryStack.stackPush().use { stack ->
                val error = stack.mallocInt(1)
                val decoder = STBVorbis.stb_vorbis_open_memory(encoded, error, null)
                require(decoder != MemoryUtil.NULL) { "Invalid Vorbis stream: ${error[0]}" }

                try {
                    return decode(decoder, STBVorbisInfo.malloc(stack))
                } finally {
                    STBVorbis.stb_vorbis_close(decoder)
                }
            }
        } finally {
            MemoryUtil.memFree(encoded)
        }
    }

    private fun decode(decoder: Long, info: STBVorbisInfo): Sound {
        STBVorbis.stb_vorbis_get_info(decoder, info)

        val channels = info.channels()
        val rate = info.sample_rate()
        require(channels in 1..2 && rate > 0)

        val samples = STBVorbis.stb_vorbis_stream_length_in_samples(decoder)
        require(samples in 1..Int.MAX_VALUE / Short.SIZE_BYTES / channels)

        val pcm = MemoryUtil.memAllocShort(samples * channels)
        try {
            val decoded = STBVorbis.stb_vorbis_get_samples_short_interleaved(decoder, channels, pcm)
            require(decoded in 1..samples) { "Empty Vorbis stream" }
            pcm.limit(decoded * channels)
            val layout = if (channels == 1) AL_FORMAT_MONO16 else AL_FORMAT_STEREO16

            return AlSound(pcm, layout, rate)
        } finally {
            MemoryUtil.memFree(pcm)
        }
    }
}
