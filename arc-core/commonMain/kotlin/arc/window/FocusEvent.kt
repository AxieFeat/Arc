package arc.window

/**
 * Window focus transition.
 *
 * @property focused Whether the window gained focus.
 * @property sequence Ordered window event number.
 * @property timeNanos Host timestamp in nanoseconds.
 * @property windowId Owning native window identity.
 */
data class FocusEvent(
    val focused: Boolean,
    override val sequence: Long,
    override val timeNanos: Long,
    override val windowId: Long
) : WindowEvent
