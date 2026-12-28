package arc.audio

/**
 * Optional [Sound] capability for selecting the coordinate frame of a voice. Use mono samples for spatial playback.
 */
interface SpatialSound : Sound {

    /**
     * Frame for [position]. Switching frames reinterprets the same coordinates without transforming them.
     * Each new voice starts in [SoundSpace.WORLD]. The setting survives pause, stop and replay.
     *
     * @throws IllegalStateException When setting the frame if the sound is closed or the backend rejects the change.
     */
    var space: SoundSpace
}
