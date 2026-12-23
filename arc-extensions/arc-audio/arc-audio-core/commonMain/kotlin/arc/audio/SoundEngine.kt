package arc.audio

import kotlin.jvm.JvmStatic
import arc.Arc.single
import arc.annotations.InternalApi

/**
 * This interface represents sound engine.
 */
interface SoundEngine {

    /**
     * Currently playing sounds.
     */
    val playing: Set<Sound>

    /**
     * Is sound engine loaded.
     */
    val isLoaded: Boolean

    /**
     * Whether this backend can create sounds directly from interleaved signed 16-bit PCM samples.
     * This reports backend capability, not whether the engine has been started.
     */
    val supportsPcm16: Boolean get() = false

    /**
     * Upload PCM samples without encoding them as an audio file. The engine must be started.
     * The backend copies the data before returning; the caller can then modify or reuse [samples].
     * Do not modify the array concurrently with this call.
     *
     * @param samples Non-empty complete frames in [layout] order.
     * @param sampleRate Number of frames per second, greater than zero.
     * @param layout Mono by default; stereo is interleaved left/right.
     * @return An owned sound. Close it to release backend resources.
     * @throws UnsupportedOperationException If this backend does not support raw PCM upload.
     * @throws IllegalArgumentException For an invalid sample rate, partial frame or unsupported buffer size.
     * @throws IllegalStateException If the engine has not been started.
     */
    fun createPcm16(samples: ShortArray, sampleRate: Int, layout: PcmLayout = PcmLayout.MONO): Sound {
        throw UnsupportedOperationException("This sound backend does not support PCM16 uploads")
    }

    /**
     * Starts the engine. It will be set [isLoaded] to `true`
     */
    fun start()

    /**
     * Stop engine. It will be set [isLoaded] to `false`
     */
    fun stop()

    /**
     * Stop playing of all sounds.
     */
    fun stopAll() {
        playing.forEach { it.stop() }
    }

    /**
     * Pause playing of all sounds.
     */
    fun pauseAll() {
        playing.forEach { it.pause() }
    }

    /**
     * Play some sound.
     *
     * @param sound Sound instance controlled by the engine.
     */
    fun play(sound: Sound)

    /**
     * Stop some sound.
     *
     * @param sound Sound instance controlled by the engine.
     */
    fun stop(sound: Sound)

    /**
     * Pause some sound.
     *
     * @param sound Sound instance controlled by the engine.
     */
    fun pause(sound: Sound)

    @InternalApi
    interface Provider {

        fun provide(): SoundEngine
    }

    companion object {

        /**
         * Find specific implementation of [SoundEngine] in current context.
         *
         * @return Instance of [SoundEngine].
         */
        @JvmStatic
        fun find(): SoundEngine {
            return single<Provider>().provide()
        }
    }
}
