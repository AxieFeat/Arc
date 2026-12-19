package arc.window

/**
 * Keyboard transition; committed text arrives separately through [UnicodeCommit].
 *
 * @property symbol Portable navigation/editing symbol.
 * @property physicalCode Stable Arc key ID, independent of the current keyboard layout.
 * @property scanCode Platform scan code.
 * @property action Key transition.
 * @property modifiers Modifier snapshot.
 * @property sequence Ordered window event number.
 * @property timeNanos Host timestamp in nanoseconds.
 * @property windowId Owning native window identity.
 * @property keyName Layout-dependent name of a printable key, if available.
 */
data class KeyboardEvent(
    val symbol: KeySymbol,
    val physicalCode: Int,
    val scanCode: Int,
    val action: KeyAction,
    val modifiers: KeyModifiers,
    override val sequence: Long,
    override val timeNanos: Long,
    override val windowId: Long,
    val keyName: String? = null
) : WindowEvent
