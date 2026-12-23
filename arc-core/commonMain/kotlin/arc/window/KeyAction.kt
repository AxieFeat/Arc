package arc.window

/**
 * Physical key or pointer-button transition.
 */
enum class KeyAction {

    /**
     * Begins a held gesture.
     */
    PRESS,

    /**
     * Repeats an already held gesture.
     */
    REPEAT,

    /**
     * Ends the gesture.
     */
    RELEASE
}
