package arc.samples

import arc.input.TouchControls
import arc.window.Contact
import arc.window.ContactPhase
import arc.window.FocusEvent
import arc.window.WindowEvents
import korlibs.math.geom.Vector2F
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class TouchTest {

    @Test
    fun consumeOneOfTwoContacts() {
        val events = WindowEvents()
        val controls = TouchControls(events, 60f) { 200f }

        val ui = events.subscribe(1) { it is Contact && it.id == 1L }
        send(events, 1, ContactPhase.DOWN, 10f, 100f)
        ui.close()
        send(events, 2, ContactPhase.DOWN, 300f, 50f)
        send(events, 1, ContactPhase.MOVE, 10f, 0f)
        send(events, 2, ContactPhase.MOVE, 310f, 45f)
        val frame = controls.read()
        assertEquals(Vector2F(0f, 0f), frame.move)
        assertEquals(Vector2F(10f, -5f), frame.look)
        assertEquals(Vector2F(0f, 0f), controls.read().look)
        send(events, 1, ContactPhase.UP, 10f, 0f)
        send(events, 1, ContactPhase.DOWN, 10f, 100f)
        send(events, 1, ContactPhase.MOVE, 10f, 40f)
        assertEquals(1f, controls.read().move.y)
        send(events, 1, ContactPhase.CANCEL, 10f, 40f)
        assertEquals(0f, controls.read().move.y)
        send(events, 2, ContactPhase.MOVE, 311f, 50f)
        events.enqueue(FocusEvent(false, events.nextSequence(), 0, 1))
        events.drain()
        assertEquals(Vector2F(0f, 0f), controls.read().look)
        controls.close()
        assertEquals(0, events.listenerCount)
        events.close()
    }

    private fun send(events: WindowEvents, id: Long, phase: ContactPhase, x: Float, y: Float) {
        events.enqueue(Contact(id, phase, x, y, events.nextSequence(), 0, 1))
        events.drain()
    }
}
