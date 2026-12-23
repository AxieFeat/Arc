package arc.window

/**
 * Fractional wheel movement without conversion to pixel distances.
 *
 * @property x Horizontal cursor position in logical units.
 * @property y Vertical cursor position in logical units.
 * @property deltaX Horizontal wheel delta.
 * @property deltaY Vertical wheel delta.
 * @property sequence Ordered window event number.
 * @property timeNanos Host timestamp in nanoseconds.
 * @property windowId Owning native window identity.
 */
data class PointerWheel(
    val x: Double,
    val y: Double,
    val deltaX: Double,
    val deltaY: Double,
    override val sequence: Long,
    override val timeNanos: Long,
    override val windowId: Long
) : WindowEvent
