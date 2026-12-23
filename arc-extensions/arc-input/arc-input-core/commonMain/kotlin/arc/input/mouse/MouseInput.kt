package arc.input.mouse

import arc.input.DeviceType
import arc.input.InputDevice
import korlibs.math.geom.Vector2F

/**
 * This interface represents mouse input device.
 *
 * @see InputDevice
 */
interface MouseInput : InputDevice {

    /**
     * Previous cursor sample in logical window units.
     */
    val previousPosition: Vector2F

    /**
     * Position of cursor in window.
     */
    var position: Vector2F

    /**
     * Accumulated movement since the last reset, in logical window units.
     */
    val displayVec: Vector2F

    override val type: DeviceType
        get() = DeviceType.MOUSE

    override val name: String
        get() = "mouse"

    /**
     * Reset [displayVec].
     */
    fun reset()

    /**
     * Discard pending movement and use the next cursor position as a new origin.
     */
    fun resetTracking() {
        reset()
    }
}
