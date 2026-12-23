package arc.audio

import kotlin.jvm.JvmStatic
import kotlin.jvm.JvmField
import arc.Arc.single
import arc.annotations.TypeFactory
import arc.asset.AssetLike
import arc.annotations.InternalApi

/**
 * This interface represents loader for sounds in specific format.
 */
interface SoundLoader {

    /**
     * Format of sounds.
     */
    val format: SoundFormat

    /**
     * Whether this backend supplies a decoder for [format]. A supported format may still
     * reject invalid data or unsupported encodings and channel counts.
     */
    val isSupported: Boolean get() = true

    /**
     * Load sound from bytes.
     *
     * @param bytes Bytes of sound.
     *
     * @return An owned sound. Close it to release backend resources.
     * @throws UnsupportedOperationException If this backend does not supply the decoder.
     */
    fun load(bytes: ByteArray): Sound

    /**
     * Load sound from asset like instance.
     *
     * @param asset Asset with bytes of sound.
     *
     * @return An owned sound. Close it to release backend resources.
     * @throws UnsupportedOperationException If this backend does not supply the decoder.
     */
    fun load(asset: AssetLike): Sound = load(asset.bytes)

    @InternalApi
    @TypeFactory
    interface Factory {

        fun create(format: SoundFormat): SoundLoader
    }

    companion object {

        /**
         * [SoundFormat.OGG] loader.
         */
        @JvmField
        val OGG = of(SoundFormat.OGG)

        /**
         * [SoundFormat.WAV] loader.
         */
        @JvmField
        val WAV = of(SoundFormat.WAV)

        /**
         * [SoundFormat.MP3] loader.
         */
        @JvmField
        val MP3 = of(SoundFormat.MP3)

        /**
         * [SoundFormat.FLAC] loader.
         */
        @JvmField
        val FLAC = of(SoundFormat.FLAC)

        /**
         * Get instance of loader for specific format.
         *
         * @param format Format for getting loader.
         *
         * @return Instance of [SoundLoader].
         */
        @JvmStatic
        fun of(format: SoundFormat): SoundLoader {
            return single<Factory>().create(format)
        }
    }
}
