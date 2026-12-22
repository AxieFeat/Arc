package arc.audio.format

import arc.audio.SoundFormat
import arc.audio.SoundLoader

internal object SoundLoaderFactory : SoundLoader.Factory {

    // Construct loaders after bootstrap has registered this factory with Arc.
    private val mp3 by lazy { UnsupportedSoundLoader(SoundFormat.MP3) }
    private val flac by lazy { UnsupportedSoundLoader(SoundFormat.FLAC) }

    override fun create(format: SoundFormat): SoundLoader {
        return when (format) {
            SoundFormat.OGG -> OggSoundLoader
            SoundFormat.WAV -> WavSoundLoader
            SoundFormat.MP3 -> mp3
            SoundFormat.FLAC -> flac
        }
    }
}
