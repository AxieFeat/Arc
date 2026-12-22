package arc.input.gamepad

import korlibs.math.geom.Vector2F
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class GamepadControlsTest {

    @Test
    fun rescalesSignedAxesAndTriggers() {
        val pad = TestGamepad()
        pad.values[GamepadAxis.LEFT_X.ordinal] = -0.5f
        pad.values[GamepadAxis.RIGHT_TRIGGER.ordinal] = 0.5f
        assertEquals(-0.5f, pad.axis(GamepadAxis.LEFT_X))
        val expected = -3f / 7f
        assertEquals(expected, pad.axis(GamepadAxis.LEFT_X, deadZone = 0.125f), TOLERANCE)
        assertEquals(0f, pad.axis(GamepadAxis.RIGHT_TRIGGER, 0.5f))
        assertEquals(0.5f, pad.axis(GamepadAxis.RIGHT_TRIGGER))
        pad.values[GamepadAxis.RIGHT_TRIGGER.ordinal] = -1f
        assertEquals(0f, pad.axis(GamepadAxis.RIGHT_TRIGGER))
    }

    @Test
    fun preservesRadialDirection() {
        val pad = TestGamepad()
        pad.values[GamepadAxis.RIGHT_X.ordinal] = 0.5f
        pad.values[GamepadAxis.RIGHT_Y.ordinal] = 0.5f
        val filtered = pad.stick(GamepadStick.RIGHT, 0.5f)
        val magnitude = sqrt(filtered.x * filtered.x + filtered.y * filtered.y)
        assertEquals(filtered.x, filtered.y)
        assertEquals((sqrt(0.5f) - 0.5f) / 0.5f, magnitude, TOLERANCE)
        assertEquals(Vector2F.ZERO, pad.stick(GamepadStick.RIGHT, deadZone = 0.75f))
    }

    @Test
    fun clampsDiagonalAndInvalidAxes() {
        val pad = TestGamepad()
        pad.values[GamepadAxis.LEFT_X.ordinal] = 1f
        pad.values[GamepadAxis.LEFT_Y.ordinal] = -1f
        val diagonal = pad.stick(GamepadStick.LEFT)
        assertEquals(sqrt(0.5f), diagonal.x, TOLERANCE)
        assertEquals(-diagonal.x, diagonal.y)
        pad.values[GamepadAxis.LEFT_X.ordinal] = Float.NaN
        assertEquals(Vector2F.ZERO, pad.stick(GamepadStick.LEFT))
        assertEquals(0f, pad.axis(GamepadAxis.LEFT_X))
    }

    @Test
    fun checksDeadZoneBounds() {
        val pad = TestGamepad()
        for (invalid in listOf(-1f, 1f, Float.NaN, Float.POSITIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { pad.stick(GamepadStick.LEFT, invalid) }
            assertFailsWith<IllegalArgumentException> { pad.axis(GamepadAxis.LEFT_X, invalid) }
        }
    }

    private class TestGamepad : Gamepad {

        override val id = GamepadId()
        override val name = "Test"
        override val connected = true
        val values = FloatArray(GamepadAxis.entries.size)

        override fun down(button: GamepadButton): Boolean = false

        override fun pressed(button: GamepadButton): Boolean = false

        override fun released(button: GamepadButton): Boolean = false

        override fun get(axis: GamepadAxis): Float = values[axis.ordinal]
    }

    private companion object {

        const val TOLERANCE = 0.00001f
    }
}
