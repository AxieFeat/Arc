package arc.window

/**
 * Pointer-button transition with the cursor position at delivery.
 *
 * @property button Stable Arc mouse button ID.
 * @property action Button transition.
 * @property x Horizontal cursor position in logical units.
 * @property y Vertical cursor position in logical units.
 * @property modifiers Modifier snapshot.
 * @property sequence Ordered window event number.
 * @property timeNanos Host timestamp in nanoseconds.
 * @property windowId Owning native window identity.
 */
data class PointerButton(
    val button: Int,
    val action: KeyAction,
    val x: Double,
    val y: Double,
    val modifiers: KeyModifiers,
    override val sequence: Long,
    override val timeNanos: Long,
    override val windowId: Long
) : WindowEvent
