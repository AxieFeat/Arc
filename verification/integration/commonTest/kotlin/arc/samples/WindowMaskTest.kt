package arc.samples

import arc.input.KeyCode
import arc.window.Contact
import arc.window.ContactPhase
import arc.window.FocusEvent
import arc.window.KeyAction
import arc.window.PointerButton
import arc.window.PointerMotion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class WindowMaskTest : WindowInputFixture() {

    @Test
    fun raisesConsumedGestureMask() {
        var seen = 0
        events.subscribe(1) { seen++; false }
        val menu = events.subscribe { true }

        events.enqueue(key(KeyCode.KEY_W, KeyAction.PRESS))
        events.enqueue(button(KeyAction.PRESS))
        events.enqueue(contact(ContactPhase.DOWN))
        events.drain()
        assertEquals(3, seen)

        events.maskAll(2)
        menu.close()
        events.enqueue(key(KeyCode.KEY_W, KeyAction.REPEAT))
        motion(1.0)
        events.enqueue(contact(ContactPhase.MOVE))
        events.enqueue(key(KeyCode.KEY_W, KeyAction.RELEASE))
        events.enqueue(button(KeyAction.RELEASE))
        events.enqueue(contact(ContactPhase.CANCEL))
        events.drain()
        assertEquals(3, seen)

        motion(2.0)
        events.enqueue(key(KeyCode.KEY_W, KeyAction.PRESS))
        events.enqueue(button(KeyAction.PRESS))
        events.enqueue(contact(ContactPhase.DOWN))
        events.drain()
        assertEquals(7, seen)
    }

    @Test
    fun preservesStrongerDispatchMask() {
        var moves = 0
        events.subscribe(1) { event ->
            if (event is PointerMotion) moves++
            false
        }
        events.subscribe {
            events.maskAll(2)
            true
        }.use {
            events.enqueue(button(KeyAction.PRESS))
            events.drain()
        }

        motion(1.0)
        events.enqueue(button(KeyAction.RELEASE))
        events.drain()
        assertEquals(0, moves)
        motion(2.0)
        events.drain()
        assertEquals(1, moves)
    }

    @Test
    fun clearsMaskAfterReleaseFailure() {
        var fail = false
        val owner = events.subscribe {
            if (fail) error("Release callback failed")
            true
        }

        events.enqueue(key(KeyCode.KEY_W, KeyAction.PRESS))
        events.drain()
        assertFalse(events.gameplayKeyDown(KeyCode.KEY_W.id))
        fail = true
        events.enqueue(key(KeyCode.KEY_W, KeyAction.RELEASE))
        assertFailsWith<IllegalStateException> { events.drain() }
        owner.close()

        events.enqueue(key(KeyCode.KEY_W, KeyAction.PRESS))
        events.drain()
        assertTrue(events.gameplayKeyDown(KeyCode.KEY_W.id))
    }

    @Test
    fun dragUsesTightestButton() {
        var moves = 0
        events.subscribe(2) { it is PointerButton && it.button == KeyCode.MOUSE_RIGHT.id }
        events.subscribe(1) { event ->
            if (event is PointerMotion) moves++
            false
        }
        events.subscribe { it is PointerButton && it.button == KeyCode.MOUSE_LEFT.id }

        val left = button(KeyAction.PRESS)
        val right = button(KeyAction.PRESS).copy(button = KeyCode.MOUSE_RIGHT.id)
        events.enqueue(left)
        events.enqueue(right)
        motion(1.0)
        events.drain()
        assertEquals(0, moves)

        events.enqueue(right.copy(action = KeyAction.RELEASE, sequence = events.nextSequence()))
        motion(2.0)
        events.drain()
        assertEquals(1, moves)
        assertFalse(events.gameplayButtonDown(KeyCode.MOUSE_LEFT.id))

        events.enqueue(right.copy(sequence = events.nextSequence()))
        events.enqueue(FocusEvent(false, events.nextSequence(), 0, 1))
        events.enqueue(FocusEvent(true, events.nextSequence(), 0, 1))
        motion(3.0)
        events.drain()
        assertEquals(2, moves)
    }

    private fun contact(phase: ContactPhase) = Contact(1L, phase, 0f, 0f, events.nextSequence(), 0, 1)
}
