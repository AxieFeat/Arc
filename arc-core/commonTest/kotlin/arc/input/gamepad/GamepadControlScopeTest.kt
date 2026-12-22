package arc.input.gamepad

import korlibs.math.geom.Vector2F
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

internal class GamepadControlScopeTest {

    @Test
    fun dispatchesOnlyAssignedDevice() {
        val first = TestPad()
        val second = TestPad()
        val actions = mutableListOf<String>()
        var analog = 0f
        val firstControls = first.controls {
            onPress(GamepadButton.SOUTH) { actions.add("jump") }
            onAxis(GamepadAxis.LEFT_TRIGGER) { value ->
                analog = value
                actions.add("axis")
            }
            onHeld(GamepadButton.EAST) { actions.add("held") }
        }
        val secondControls = second.controls {
            onPress(GamepadButton.SOUTH) { actions.add("second") }
        }
        first.press = GamepadButton.SOUTH
        first.held = GamepadButton.EAST
        first.values[GamepadAxis.LEFT_TRIGGER.ordinal] = 0.5f
        firstControls.dispatch()
        secondControls.dispatch()
        assertEquals(listOf("jump", "axis", "held"), actions)
        assertEquals(0.5f, analog)
        actions.clear()
        first.connected = false
        firstControls.dispatch()
        assertEquals(listOf("axis"), actions)
        assertEquals(0f, analog)
    }

    @Test
    fun filtersStickAndReleases() {
        val pad = TestPad()
        var stick = Vector2F.ZERO
        var releases = 0
        val controls = pad.controls {
            onStick(GamepadStick.LEFT, deadZone = 0.5f) { stick = it }
            onRelease(GamepadButton.BACK) { releases++ }
        }
        pad.values[GamepadAxis.LEFT_X.ordinal] = 1f
        pad.release = GamepadButton.BACK
        controls.dispatch()
        assertEquals(Vector2F(1f, 0f), stick)
        assertEquals(1, releases)
        pad.connected = false
        controls.dispatch()
        assertEquals(Vector2F.ZERO, stick)
        assertEquals(1, releases)
    }

    @Test
    fun builderClosesOnSuccessAndError() {
        val pad = TestPad()
        var builder: GamepadControlScope.Builder? = null
        val control = pad.controls { builder = this }
        assertFailsWith<IllegalStateException> {
            assertNotNull(builder).onPress(GamepadButton.SOUTH) {}
        }
        control.dispatch()
        assertFailsWith<IllegalArgumentException> {
            pad.controls {
                builder = this
                onAxis(GamepadAxis.LEFT_X, deadZone = 1f) {}
            }
        }
        assertFailsWith<IllegalStateException> { assertNotNull(builder).onHeld(GamepadButton.SOUTH) {} }
    }

    private class TestPad : Gamepad {

        override val id = GamepadId()
        override val name = "Test"
        override var connected = true
        var press: GamepadButton? = null
        var release: GamepadButton? = null
        var held: GamepadButton? = null
        val values = FloatArray(GamepadAxis.entries.size)

        override fun down(button: GamepadButton): Boolean = held == button

        override fun pressed(button: GamepadButton): Boolean = press == button

        override fun released(button: GamepadButton): Boolean = release == button

        override fun get(axis: GamepadAxis): Float = values[axis.ordinal]
    }
}
