package arc.window

/**
 * Text committed by the host's text-input pipeline.
 *
 * @property text Committed Unicode text.
 * @property sequence Ordered window event number.
 * @property timeNanos Host timestamp in nanoseconds.
 * @property windowId Owning native window identity.
 */
data class UnicodeCommit(
    val text: String,
    override val sequence: Long,
    override val timeNanos: Long,
    override val windowId: Long
) : WindowEvent
