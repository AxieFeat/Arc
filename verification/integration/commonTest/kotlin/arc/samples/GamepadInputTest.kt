package arc.samples

import arc.input.WindowInputEngine
import arc.input.gamepad.Gamepad
import arc.input.gamepad.GamepadAxis
import arc.input.gamepad.GamepadButton
import arc.input.gamepad.Gamepads
import arc.input.gamepad.SampledGamepad
import arc.window.WindowEvents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GamepadInputTest {

    @Test
    fun opensAndClosesLazily() {
        val events = WindowEvents()
        val input = WindowInputEngine()
        var opens = 0
        var closes = 0
        val source = Gamepads.Source {
            opens++
            object : Gamepads.Session {
                override val connected: List<Gamepad> = emptyList()
                override fun poll() = Unit
                override fun close() {
                    closes++
                }
            }
        }

        input.hook(events, source)
        assertEquals(0, opens)
        assertSame(input.gamepads, input.gamepads)
        assertEquals(1, opens)
        events.close()
        assertSame(Gamepads.NONE, input.gamepads)
        assertEquals(1, closes)
        input.close()
        assertEquals(1, closes)
        WindowEvents().use { fresh ->
            input.hook(fresh)
            assertSame(Gamepads.NONE, input.gamepads)
        }
    }

    @Test
    fun neutralizesUnusableAxes() {
        val pad = SampledGamepad("controller")
        val axes = floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, -2f, 2f, -1f, 2f)
        pad.sample(GamepadButton.SOUTH.mask, axes)
        assertFalse(pad.pressed(GamepadButton.SOUTH))
        assertEquals(0f, pad[GamepadAxis.LEFT_X])
        assertEquals(0f, pad[GamepadAxis.LEFT_Y])
        assertEquals(-1f, pad[GamepadAxis.RIGHT_X])
        assertEquals(1f, pad[GamepadAxis.RIGHT_Y])
        assertEquals(0f, pad[GamepadAxis.LEFT_TRIGGER])
        assertEquals(1f, pad[GamepadAxis.RIGHT_TRIGGER])
        axes.fill(0f)
        assertEquals(1f, pad[GamepadAxis.RIGHT_Y])
        pad.sample(GamepadButton.EAST.mask, axes)
        assertTrue(pad.released(GamepadButton.SOUTH))
        assertTrue(pad.pressed(GamepadButton.EAST))
        pad.disconnect()
        assertFalse(pad.released(GamepadButton.SOUTH))
        assertFalse(pad.down(GamepadButton.EAST))
        assertFalse(pad.connected)
        assertEquals(0f, pad[GamepadAxis.RIGHT_TRIGGER])
        assertFailsWith<IllegalStateException> { pad.sample(0, axes) }
    }
}
