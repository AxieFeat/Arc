package arc.window

/**
 * A gesture retains its pointer ID through its final UP or CANCEL event.
 */
enum class ContactPhase {

    /**
     * Initial contact.
     */
    DOWN,

    /**
     * Position changed.
     */
    MOVE,

    /**
     * Normal release.
     */
    UP,

    /**
     * The system interrupted this gesture.
     */
    CANCEL
}
