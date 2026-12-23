package arc.input.gamepad

import arc.annotations.InternalApi

/**
 * Backend state for one connection. [sample] accepts standardized button bits and axes,
 * copying into owned storage. The owning backend publishes disconnection exactly once.
 */
@InternalApi
class SampledGamepad(override val name: String) : Gamepad {

    override val id = GamepadId()
    override var connected = true
        private set

    private val axes = FloatArray(GamepadAxis.entries.size)
    private var current = 0
    private var previous = 0
    private var seeded = false

    override fun down(button: GamepadButton): Boolean = (current and button.mask) != 0

    override fun pressed(button: GamepadButton): Boolean = (current and previous.inv() and button.mask) != 0

    override fun released(button: GamepadButton): Boolean = (previous and current.inv() and button.mask) != 0

    override fun get(axis: GamepadAxis): Float = axes[axis.ordinal]

    /**
     * Publish one complete poll. Nonfinite axis values are neutral and finite values are clamped.
     *
     * @param buttons Bitwise union of the held [GamepadButton.mask] values.
     * @param values Standardized axis values in [GamepadAxis] order.
     */
    fun sample(buttons: Int, values: FloatArray) {
        check(connected) { "Gamepad has disconnected" }
        require(values.size == axes.size) { "Expected ${axes.size} gamepad axes" }
        previous = if (seeded) current else buttons
        current = buttons
        seeded = true
        for (index in axes.indices) {
            val value = values[index]
            val minimum = if (index >= GamepadAxis.LEFT_TRIGGER.ordinal) 0f else -1f
            axes[index] = if (value.isFinite()) value.coerceIn(minimum, 1f) else 0f
        }
    }

    /** Retire this identity permanently and discard held state and edges. */
    fun disconnect() {
        connected = false
        current = 0
        previous = 0
        axes.fill(0f)
    }
}
