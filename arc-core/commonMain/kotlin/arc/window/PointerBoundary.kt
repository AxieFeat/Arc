package arc.window

/**
 * Cursor entry or exit from the window.
 *
 * @property entered Whether the cursor entered the window.
 * @property sequence Ordered window event number.
 * @property timeNanos Host timestamp in nanoseconds.
 * @property windowId Owning native window identity.
 */
data class PointerBoundary(
    val entered: Boolean,
    override val sequence: Long,
    override val timeNanos: Long,
    override val windowId: Long
) : WindowEvent
