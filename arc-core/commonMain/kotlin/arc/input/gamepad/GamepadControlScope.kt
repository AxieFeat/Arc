package arc.input.gamepad

import korlibs.math.geom.Vector2F

/**
 * A reusable set of callbacks for exactly one controller connection. Call [dispatch] once
 * after the session's poll, on the window thread. This is not a native registration:
 * discarding the scope stops dispatch, and reconnecting never reassigns it.
 */
class GamepadControlScope internal constructor(private val actions: List<() -> Unit>) {

    /**
     * Invokes callbacks in declaration order against the current sample. Analog callbacks
     * receive neutral input after disconnect; button callbacks do not synthesize edges.
     * Exceptions from an action propagate to the caller.
     */
    fun dispatch() {
        for (index in actions.indices) {
            actions[index]()
        }
    }

    /** Callback for one filtered analog float, without requiring boxed generic input. */
    fun interface AxisAction {

        /**
         * @param value Current filtered analog value.
         */
        fun update(value: Float)
    }

    /** Callback for a filtered radial stick sample. */
    fun interface StickAction {

        /**
         * @param value Current filtered stick direction and magnitude.
         */
        fun update(value: Vector2F)
    }

    /** Receiver valid only inside the [controls] declaration. */
    class Builder internal constructor(private val pad: Gamepad, target: MutableList<() -> Unit>) {

        private var target: MutableList<() -> Unit>? = target

        /**
         * Declares a callback for the last sample's newly pressed button.
         * @param button Controller button position.
         * @param action Callback invoked if that control was pressed.
         */
        fun onPress(button: GamepadButton, action: () -> Unit) {
            append { if (pad.connected && pad.pressed(button)) action() }
        }

        /**
         * Declares a callback for the last sample's newly released button.
         * @param button Controller button position.
         * @param action Callback invoked if that control was released.
         */
        fun onRelease(button: GamepadButton, action: () -> Unit) {
            append { if (pad.connected && pad.released(button)) action() }
        }

        /**
         * Declares a continuous callback for a held button.
         * @param button Controller button position.
         * @param action Callback invoked every dispatched sample while that button is down.
         */
        fun onHeld(button: GamepadButton, action: () -> Unit) {
            append { if (pad.connected && pad.down(button)) action() }
        }

        /**
         * Declares a continuous, individually filtered analog axis callback.
         * @param axis Standardized input axis.
         * @param deadZone Absolute threshold in [0, 1).
         * @param action Callback receiving filtered input, including neutral samples.
         */
        fun onAxis(axis: GamepadAxis, deadZone: Float = 0f, action: AxisAction) {
            validateDeadZone(deadZone)
            append {
                action.update(if (pad.connected) pad.axis(axis, deadZone) else 0f)
            }
        }

        /**
         * Declares a continuous radially filtered stick callback.
         * @param stick Pair of standardized channels.
         * @param deadZone Radial threshold in [0, 1).
         * @param action Callback receiving filtered direction and magnitude.
         */
        fun onStick(stick: GamepadStick, deadZone: Float = 0f, action: StickAction) {
            validateDeadZone(deadZone)
            append {
                action.update(if (pad.connected) pad.stick(stick, deadZone) else Vector2F.ZERO)
            }
        }

        internal fun finish() {
            target = null
        }

        private fun append(action: () -> Unit) {
            checkNotNull(target) { "Gamepad control declaration has finished" }.add(action)
        }
    }
}

/**
 * Builds a controller-owned input dispatch scope without touching the native input subsystem.
 * Declaration order is preserved and the receiver is closed when [configure] returns or fails.
 *
 * @param configure Button and analog callback declarations.
 * @return Reusable scope bound only to this connection.
 */
fun Gamepad.controls(configure: GamepadControlScope.Builder.() -> Unit): GamepadControlScope {
    val actions = buildList {
        val declarations = GamepadControlScope.Builder(this@controls, this)
        try {
            declarations.configure()
        } finally {
            declarations.finish()
        }
    }
    return GamepadControlScope(actions)
}
