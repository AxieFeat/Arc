package arc.audio

/**
 * Optional [SoundEngine] capability for one listener shared by all voices in the engine.
 */
interface SpatialSoundEngine : SoundEngine {

    /**
     * Apply [pose] to the running engine. Each fresh OpenAL context starts with the default [ListenerPose].
     * Coordinate updates through one owner. Backend failure may leave a partially updated pose.
     *
     * @param pose Finite world position and an orthonormal forward/up frame.
     *
     * @throws IllegalStateException If the engine is stopped or the backend rejects the update.
     */
    fun setListener(pose: ListenerPose)
}
