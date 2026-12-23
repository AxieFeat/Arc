package arc.samples

import arc.input.CameraControls
import arc.input.KeyCode
import arc.input.onPress
import arc.input.onRelease
import arc.window.KeyAction
import arc.window.KeyModifiers
import arc.window.KeyboardEvent
import arc.window.PointerButton
import arc.window.UnicodeCommit
import korlibs.math.geom.Vector2F
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class WindowInputTest : WindowInputFixture() {

    @Test
    fun movesByPhysicalKey() {
        val text = mutableListOf<String>()
        val keys = mutableListOf<KeyCode>()
        input.keyboard.onPress(KeyCode.ANY_KEY) { keys.add(it) }
        events.subscribe {
            if (it is UnicodeCommit) text.add(it.text)
            false
        }

        CameraControls(input).use { controls ->
            val w = key(KeyCode.KEY_W, KeyAction.PRESS).copy(keyName = "ц", scanCode = 17, modifiers = KeyModifiers(shift = true))
            events.enqueue(w)
            events.enqueue(UnicodeCommit("Ц", events.nextSequence(), 0, 1))
            events.enqueue(key(KeyCode.UNKNOWN, KeyAction.PRESS))
            events.enqueue(key(KeyCode.KEY_W, KeyAction.REPEAT).copy(keyName = "w"))
            events.drain()

            assertEquals(listOf("Ц"), text)
            assertEquals(listOf(KeyCode.KEY_W), keys)
            assertEquals(Vector2F(0f, 1f), controls.read().move)
            assertFalse(input.physicalKeyboard.isPressed(KeyCode.KEY_W))

            events.enqueue(key(KeyCode.KEY_W, KeyAction.RELEASE))
            events.drain()
            assertEquals(zero, controls.read().move)
        }
    }

    @Test
    fun keepsGesturesMaskedAfterUi() {
        var callbacks = 0
        input.keyboard.onPress(KeyCode.ANY_KEY) { callbacks++ }
        input.keyboard.onRelease(KeyCode.ANY_KEY) { callbacks++ }
        input.mouse.onPress(KeyCode.ANY_MOUSE) { callbacks++ }
        input.mouse.onRelease(KeyCode.ANY_MOUSE) { callbacks++ }

        events.deferAutomaticDelivery().use {
            var consumed = 0
            val menu = events.subscribe(100) {
                val owns = it is KeyboardEvent || it is PointerButton
                if (owns) consumed++
                owns
            }

            events.enqueue(key(KeyCode.KEY_W, KeyAction.PRESS))
            events.enqueue(button(KeyAction.PRESS))
            events.drainAutomatically()
            assertEquals(0, consumed)

            events.drain()
            assertEquals(2, consumed)
            menu.close()
            assertFalse(input.keyboard.isPressed(KeyCode.KEY_W))
            assertFalse(input.mouse.isPressed(KeyCode.MOUSE_LEFT))

            events.enqueue(key(KeyCode.KEY_W, KeyAction.REPEAT))
            motion(20.0)
            motion(80.0)
            events.enqueue(key(KeyCode.KEY_W, KeyAction.RELEASE))
            events.enqueue(button(KeyAction.RELEASE))
            events.drain()
            assertEquals(0, callbacks)
            assertEquals(zero, input.mouse.displayVec)
        }

        motion(500.0)
        events.enqueue(key(KeyCode.KEY_W, KeyAction.PRESS))
        events.enqueue(button(KeyAction.PRESS))
        events.drainAutomatically()
        events.drainAutomatically()
        assertEquals(2, callbacks)
        assertTrue(input.keyboard.isPressed(KeyCode.KEY_W))
        assertTrue(input.mouse.isPressed(KeyCode.MOUSE_LEFT))
        assertEquals(zero, input.mouse.displayVec)
    }
}
