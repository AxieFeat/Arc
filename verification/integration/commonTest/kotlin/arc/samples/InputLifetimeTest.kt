package arc.samples

import arc.input.CameraControls
import arc.input.KeyCode
import arc.input.onScroll
import arc.window.FocusEvent
import arc.window.KeyAction
import arc.window.KeyModifiers
import arc.window.KeySymbol
import arc.window.KeyboardEvent
import arc.window.PointerWheel
import arc.window.WindowEvents
import korlibs.math.geom.Vector2F
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class InputLifetimeTest : WindowInputFixture() {

    @Test
    fun resetsHeldKeysAndMotion() {
        val captures = mutableListOf<Boolean>()
        CameraControls(input) { captures.add(it) }.use { controls ->
            events.enqueue(key(KeyCode.KEY_W, KeyAction.PRESS))
            events.enqueue(button(KeyAction.PRESS))
            motion(1.0)
            motion(2.0)
            events.drain()
            events.maskAll()
            assertEquals(zero, controls.read().move)
            assertFalse(input.mouse.isPressed(KeyCode.MOUSE_LEFT))

            events.subscribe { it is FocusEvent }
            events.enqueue(key(KeyCode.KEY_D, KeyAction.PRESS))
            motion(10.0)
            motion(40.0)
            events.enqueue(FocusEvent(false, events.nextSequence(), 0, 1))
            events.drain()
            assertEquals(zero, input.mouse.displayVec)
            assertEquals(zero, controls.read().move)

            events.enqueue(key(KeyCode.KEY_E, KeyAction.PRESS))
            events.enqueue(key(KeyCode.KEY_D, KeyAction.PRESS))
            motion(100.0)
            motion(150.0)
            events.drain()
            assertEquals(zero, input.mouse.displayVec)
            assertFalse(input.keyboard.isPressed(KeyCode.KEY_D))
            assertEquals(listOf(true), captures)

            events.enqueue(FocusEvent(true, events.nextSequence(), 0, 1))
            motion(800.0)
            motion(801.5)
            events.drain()
            assertEquals(Vector2F(1.5f, 0f), controls.read().look)
            assertEquals(zero, controls.read().look)

            events.enqueue(key(KeyCode.KEY_E, KeyAction.PRESS))
            events.enqueue(key(KeyCode.KEY_E, KeyAction.REPEAT))
            events.enqueue(key(KeyCode.KEY_E, KeyAction.RELEASE))
            events.drain()
            assertEquals(listOf(true, false), captures)
        }

        events.enqueue(key(KeyCode.KEY_E, KeyAction.PRESS))
        events.drain()
        assertEquals(listOf(true, false), captures)
    }

    @Test
    fun detachesAfterCloseFailure() {
        val failure = IllegalStateException("Window cleanup failed")
        val callbacks = mutableListOf<Int>()
        events.onClose { callbacks.add(1) }
        events.onClose { throw failure }
        events.onClose { callbacks.add(2) }
        motion(0.0)
        motion(2.0)
        events.drain()

        assertSame(failure, assertFailsWith<IllegalStateException> { events.close() })
        assertEquals(listOf(2, 1), callbacks)
        assertEquals(zero, input.mouse.position)
        assertEquals(0, events.listenerCount)
    }

    @Test
    fun unhooksOnWindowChangeAndClose() {
        val next = WindowEvents()
        var scroll = 0.0
        input.mouse.onScroll { _, y -> scroll += y }

        events.enqueue(button(KeyAction.PRESS))
        motion(10.0)
        motion(20.0)
        events.drain()
        assertTrue(input.mouse.isPressed(KeyCode.MOUSE_LEFT))
        input.hook(next)
        input.hook(next)
        events.close()
        assertEquals(0, events.listenerCount)
        assertEquals(1, next.listenerCount)
        assertEquals(zero, input.mouse.displayVec)
        assertFalse(input.mouse.isPressed(KeyCode.MOUSE_LEFT))

        next.enqueue(PointerWheel(0.0, 0.0, 1.0, 2.5, next.nextSequence(), 0, 2))
        next.enqueue(KeyboardEvent(KeySymbol.A, KeyCode.KEY_A.id, 0, KeyAction.PRESS, KeyModifiers(), next.nextSequence(), 0, 2))
        next.drain()
        assertEquals(2.5, scroll)
        assertTrue(input.keyboard.isPressed(KeyCode.KEY_A))
        next.close()
        assertEquals(0, next.listenerCount)
        assertFalse(input.keyboard.isPressed(KeyCode.KEY_A))
    }
}
