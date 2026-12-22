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
