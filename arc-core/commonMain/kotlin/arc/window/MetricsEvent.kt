package arc.window

/**
 * A new geometry snapshot.
 *
 * @property metrics Updated logical and framebuffer geometry.
 * @property sequence Ordered window event number.
 * @property timeNanos Host timestamp in nanoseconds.
 * @property windowId Owning native window identity.
 */
data class MetricsEvent(
    val metrics: WindowMetrics,
    override val sequence: Long,
    override val timeNanos: Long,
    override val windowId: Long
) : WindowEvent
