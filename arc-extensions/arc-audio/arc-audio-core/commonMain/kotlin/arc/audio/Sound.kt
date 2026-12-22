package arc.audio

import korlibs.math.geom.Vector3F

/**
 * An owned sound with playback controls. Close it once it is no longer needed.
 * Loading a sound on OpenAL retains its samples without reserving a mixer source. Only playing
 * and paused sounds consume a source; stopping or finishing playback makes it available again.
 */
interface Sound : AutoCloseable {

    /**
     * Indicates whether the sound is currently playing.
     *
     * This property provides a boolean value:
     * - `true` if the sound is actively being played.
     * - `false` if the sound is stopped or has not started playing.
     */
    val isPlaying: Boolean

    /**
     * Indicates whether the sound is currently paused.
     */
    val isPaused: Boolean

    /**
     * Volume value of this sound.
     */
    var volume: Float

    /**
     * Pitch value of this sound.
     */
    var pitch: Float

    /**
     * Position value of this sound.
     */
    var position: Vector3F

    /**
     * Is this sound looping.
     */
    var isLoop: Boolean

    /** Whether this sound can create separately controlled playbacks of the same sample data. */
    val supportsIndependentVoices: Boolean get() = false

    /**
     * Create an idle voice of the same audio without decoding or uploading the samples again.
     * Each voice has its own playback position, controls and completion callback. A new voice
     * starts at gain and pitch one, the origin, and with looping disabled, regardless of this voice's state.
     *
     * @return An owned sound. Close each voice separately; closing this sound does not invalidate its siblings.
     * @throws UnsupportedOperationException If this sound does not support independent voices.
     * @throws IllegalStateException If this sound is already closed or its engine has stopped.
     */
    fun createVoice(): Sound {
        throw UnsupportedOperationException("This sound does not support independent voices")
    }

    /**
     * Start this sound, resume it if paused, or restart it from the beginning if already playing.
     * Each call replaces the previous completion callback. On OpenAL a new play may fail when
     * all mixer sources are in use; the idle sound can be tried again after another source stops.
     *
     * @param volume Volume of sound.
     * @param pitch Pitch of sound.
     * @param position Position for playing.
     * @param loop Loop sound?
     * @param end Called once on natural completion, unless stopped or replaced.
     */
    fun play(
        volume: Float = this.volume,
        pitch: Float = this.pitch,
        position: Vector3F = this.position,
        loop: Boolean = this.isLoop,
        end: Sound.() -> Unit = {}
    )

    /**
     * Stops the currently playing sound.
     * If no sound is playing, this method has no effect.
     */
    fun stop()

    /**
     * Pause playing sound.
     */
    fun pause()

    /**
     * Stop playback and release the resources owned by this sound.
     */
    override fun close() {
        stop()
    }
}
