package arc.audio

/**
 * Coordinate frame for a spatial voice. Both frames use the same distance units.
 */
enum class SoundSpace {

    /**
     * Fixed world coordinates independent of listener movement.
     */
    WORLD,

    /**
     * Listener-local offset, with positive X right, positive Y up and negative Z ahead.
     */
    LISTENER_RELATIVE,
}
