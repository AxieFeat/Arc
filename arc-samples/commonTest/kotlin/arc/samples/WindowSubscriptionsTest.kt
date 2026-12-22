package arc.samples

import arc.window.FocusEvent
import arc.window.WindowEvents
import kotlin.test.Test
import kotlin.test.assertEquals

class WindowSubscriptionsTest {

    @Test
    fun repeatedUnsubscribeDoesNotDetachAnotherCloseHandler() {
        val events = WindowEvents()
        var calls = 0
        val callback: () -> Unit = { calls++ }
        val first = events.onClose(callback)
        events.onClose(callback)

        first.close()
        first.close()
        events.close()
        assertEquals(1, calls)
    }

    @Test
    fun mutationsAffectOnlyEligibleListeners() {
        WindowEvents().use { events ->
            val calls = mutableListOf<String>()
            val removed = events.subscribe { calls.add("removed"); false }
            events.subscribe(1) {
                removed.close()
                calls.add("first")
                events.subscribe { calls.add("new"); false }
                false
            }

            repeat(2) { events.enqueue(FocusEvent(true, events.nextSequence(), 0, 1)) }
            events.drain()
            assertEquals(listOf("first", "first", "new"), calls)
        }
    }
}
