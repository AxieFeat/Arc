package arc.audio.format

import arc.audio.Sound
import arc.audio.SoundFormat

internal class UnsupportedSoundLoader(format: SoundFormat) : AbstractSoundLoader(format) {

    override val isSupported: Boolean get() = false

    override fun load(bytes: ByteArray): Sound {
        throw UnsupportedOperationException("The OpenAL backend has no decoder for $format")
    }
}
