package arc.window

/**
 * Modifier snapshot associated with an input event.
 *
 * @property shift Shift modifier is held.
 * @property control Control modifier is held.
 * @property alt Alt modifier is held.
 * @property meta Platform meta modifier is held.
 */
data class KeyModifiers(
    val shift: Boolean = false,
    val control: Boolean = false,
    val alt: Boolean = false,
    val meta: Boolean = false
)
