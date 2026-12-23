package arc.window

import korlibs.math.geom.Vector2F

/**
 * Cursor movement in logical window units.
 *
 * @property x Horizontal cursor position.
 * @property y Vertical cursor position.
 * @property sequence Ordered window event number.
 * @property timeNanos Host timestamp in nanoseconds.
 * @property windowId Owning native window identity.
 * @property relative Displacement from a relative input device, independent of the absolute cursor position.
 */
data class PointerMotion(
    val x: Double,
    val y: Double,
    override val sequence: Long,
    override val timeNanos: Long,
    override val windowId: Long,
    val relative: Vector2F? = null
) : WindowEvent
