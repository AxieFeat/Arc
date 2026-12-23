package arc.input

import arc.input.keyboard.KeyboardInput

/**
 * This interface represents some input device (e.g. Keyboard or Mouse).
 *
 * @see KeyboardInput
 */
interface InputDevice : BindingHolder {

    /**
     * Name of device.
     */
    val name: String

    /**
     * Type of device.
     */
    val type: DeviceType

    /**
     * Whether the button is currently pressed.
     *
     * @param key Key to check
     *
     * @return True if the key is pressed.
     */
    fun isPressed(key: KeyCode): Boolean

    /**
     * Whether this control is currently up. This is level polling, not a release edge.
     * To observe release transitions, register a binding with [Binding.onRelease].
     *
     * @param key Key to check.
     *
     * @return True if the key is released.
     */
    fun isReleased(key: KeyCode): Boolean
}
