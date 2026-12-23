package arc.input.gamepad

import korlibs.math.geom.Vector2F
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Reads one analog input with an optional continuous, rescaled dead zone.
 * Raw [Gamepad.get] remains available for applications requiring unfiltered values.
 *
 * @param axis Standardized axis; triggers remain nonnegative.
 * @param deadZone Absolute input threshold in [0, 1).
 * @return Neutral zero inside the dead zone; remaining travel is mapped to the original range.
 * @throws IllegalArgumentException If [deadZone] is nonfinite, negative or at least one.
 */
fun Gamepad.axis(axis: GamepadAxis, deadZone: Float = 0f): Float {
    validateDeadZone(deadZone)
    val raw = this[axis]
    if (!raw.isFinite()) return 0f
    val value = when (axis) {
        GamepadAxis.LEFT_TRIGGER, GamepadAxis.RIGHT_TRIGGER -> raw.coerceIn(0f, 1f)
        else -> raw.coerceIn(-1f, 1f)
    }
    val magnitude = abs(value)
    if (magnitude <= deadZone) return 0f
    val scaled = (magnitude - deadZone) / (1f - deadZone)
    return if (value < 0f) -scaled else scaled
}

/**
 * Reads a stick with a radial, rescaled dead zone. Unlike independent per-axis
 * thresholds this preserves the direction of diagonal movement. The result is
 * constrained to the unit circle, so moving diagonally does not increase speed.
 *
 * @param stick Pair of axes to sample.
 * @param deadZone Radial input threshold in [0, 1).
 * @return Filtered direction and magnitude, positive right/down as in the raw axes.
 * @throws IllegalArgumentException If [deadZone] is nonfinite, negative or at least one.
 */
fun Gamepad.stick(stick: GamepadStick, deadZone: Float = 0f): Vector2F {
    validateDeadZone(deadZone)
    val rawX = this[stick.horizontal]
    val rawY = this[stick.vertical]
    if (!rawX.isFinite() || !rawY.isFinite()) return Vector2F.ZERO
    val x = rawX.coerceIn(-1f, 1f)
    val y = rawY.coerceIn(-1f, 1f)
    val magnitude = sqrt(x * x + y * y)
    if (magnitude <= deadZone) return Vector2F.ZERO

    val scaled = (minOf(1f, magnitude) - deadZone) / (1f - deadZone)
    val factor = scaled / magnitude
    return Vector2F(x * factor, y * factor)
}

internal fun validateDeadZone(deadZone: Float) {
    require(deadZone >= 0f && deadZone < 1f) { "Gamepad dead zone must be in [0, 1)" }
}
