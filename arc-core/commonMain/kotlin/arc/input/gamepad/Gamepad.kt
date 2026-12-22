package arc.input.gamepad

/**
 * One standardized controller connection in a [Gamepads] session. Keep this object (or [id])
 * when assigning a controller to a player: another device reusing its native slot will never
 * inherit this connection. All reads and polling belong to the window owner's thread.
 */
interface Gamepad {

    /** Opaque identity of this connection, unique within and across sessions. */
    val id: GamepadId

    /** Display name supplied by the backend, not a unique identifier. */
    val name: String

    /** Whether the last poll still included this connection. A disconnected object stays neutral. */
    val connected: Boolean

    /**
     * @param button Physical position on the standardized layout.
     * @return Whether the button is currently down.
     */
    fun down(button: GamepadButton): Boolean

    /**
     * @param button Physical position on the standardized layout.
     * @return Whether this button changed from up to down in the last poll.
     */
    fun pressed(button: GamepadButton): Boolean

    /**
     * @param button Physical position on the standardized layout.
     * @return Whether this button changed from down to up in the last poll.
     */
    fun released(button: GamepadButton): Boolean

    /**
     * @param axis Standardized analog channel.
     * @return Stick position in [-1, 1] (right and down positive), or trigger pressure in [0, 1].
     */
    operator fun get(axis: GamepadAxis): Float
}
