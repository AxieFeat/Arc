package arc.window

/**
 * An event in a window's ordered transport.
 */
interface WindowEvent {

    /**
     * Monotonic sequence assigned by the owning window.
     */
    val sequence: Long

    /**
     * Host timestamp in nanoseconds.
     */
    val timeNanos: Long

    /**
     * Native window identity associated with the event.
     */
    val windowId: Long
}
