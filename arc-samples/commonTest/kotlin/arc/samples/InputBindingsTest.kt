package arc.samples

import arc.input.Binding
import arc.input.KeyCode
import arc.input.WindowInputEngine
import arc.input.bind
import arc.input.bindings
import arc.input.unbind
import arc.window.KeyAction
import arc.window.KeyboardEvent
import arc.window.PointerWheel
import arc.window.WindowEvents
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class InputBindingsTest : WindowInputFixture() {

    private val control = KeyCode.KEY_LCONTROL
    private val click = KeyCode.MOUSE_LEFT

    @Test
    fun chordAcceptsEitherLastDeviceButNotRepeatsOrMaskedPresses() {
        var completed = 0
        input.bindings {
            onChord("inspect", control, click) { completed++ }
        }.use {
            events.enqueue(key(control, KeyAction.PRESS))
            events.enqueue(button(KeyAction.PRESS))
            events.enqueue(key(control, KeyAction.REPEAT))
            events.enqueue(button(KeyAction.RELEASE))
            events.enqueue(key(control, KeyAction.RELEASE))
            events.enqueue(button(KeyAction.PRESS))
            events.enqueue(key(control, KeyAction.PRESS))
            events.drain()
            assertEquals(2, completed)
            events.enqueue(key(control, KeyAction.RELEASE))
            events.drain()

            val menu = events.subscribe { event -> event is KeyboardEvent }
            events.enqueue(key(control, KeyAction.PRESS))
            events.drain()
            menu.close()
            events.enqueue(button(KeyAction.RELEASE))
            events.enqueue(button(KeyAction.PRESS))
            events.enqueue(key(control, KeyAction.REPEAT))
            events.enqueue(key(control, KeyAction.RELEASE))
            events.drain()
            assertEquals(2, completed)
        }

        events.enqueue(key(control, KeyAction.PRESS))
        events.drain()
        assertEquals(2, completed)
    }

    @Test
    fun receivesPhysicalControlsAndRemovesOnlyOwnedBindings() {
        val down = mutableListOf<KeyCode>()
        val up = mutableListOf<KeyCode>()
        var scroll = 0.0
        val scope = input.bindings {
            onPress("down", KeyCode.ANY) { down.add(it) }
            onRelease("up", KeyCode.ANY) { up.add(it) }
            onScroll("wheel") { _, vertical -> scroll += vertical }
        }

        events.enqueue(key(control, KeyAction.PRESS))
        events.enqueue(button(KeyAction.PRESS))
        events.enqueue(button(KeyAction.RELEASE))
        events.enqueue(key(control, KeyAction.RELEASE))
        events.enqueue(PointerWheel(0.0, 0.0, 0.0, 2.0, events.nextSequence(), 0, 1))
        events.drain()
        assertEquals(listOf(control, click), down)
        assertEquals(listOf(click, control), up)
        assertEquals(2.0, scroll)

        input.mouse.unbind("down")
        val replacement = object : Binding {
            override val id = "down"
            override val key = click
        }
        input.mouse.bind(replacement)
        scope.close()
        scope.close()
        assertSame(replacement, input.mouse.bindingProcessor["down"])
        assertNull(input.keyboard.bindingProcessor["down"])
        assertFailsWith<IllegalStateException> { scope.onScroll("closed") { _, _ -> } }
    }

    @Test
    fun queuedCallbacksCannotEscapeTheirBindingOrOwningWindow() {
        val work = mutableListOf<() -> Unit>()
        val delivered = mutableListOf<String>()
        WindowInputEngine { action -> work.add(action) }.use { delayed ->
            delayed.hook(events)
            val original = delayed.bindings { onPress("action", control) { delivered.add("old") } }
            events.enqueue(key(control, KeyAction.PRESS))
            events.drain()
            original.close()

            delayed.bindings { onPress("action", control) { delivered.add("new") } }.use {
                work.removeFirst().invoke()
                assertTrue(delivered.isEmpty())
                events.enqueue(key(control, KeyAction.RELEASE))
                events.enqueue(key(control, KeyAction.PRESS))
                events.drain()
                WindowEvents().use { next ->
                    delayed.hook(next)
                    for (callback in work) {
                        callback()
                    }
                    work.clear()
                    assertTrue(delivered.isEmpty())
                    next.enqueue(key(control, KeyAction.PRESS))
                    next.drain()
                    work.removeFirst().invoke()
                    assertEquals(listOf("new"), delivered)
                }
            }
        }
    }

    @Test
    fun removalInsideSynchronousDispatchSkipsLaterBinding() {
        var calls = 0
        input.bindings {
            onPress("remove", control) { input.keyboard.unbind("later") }
            onPress("later", control) { calls++ }
        }.use {
            events.enqueue(key(control, KeyAction.PRESS))
            events.drain()
            assertEquals(0, calls)
        }
    }

    @Test
    fun failedConfigurationReleasesPartialCrossDeviceRegistration() {
        input.bindings {
            onPress("taken", click) {}
        }.use {
            assertFailsWith<IllegalArgumentException> {
                input.bindings {
                    onPress("temporary", control) {}
                    onChord("taken", control, click) {}
                }
            }
            assertTrue(input.keyboard.bindingProcessor.bindings.isEmpty())
            assertEquals(listOf("taken"), input.mouse.bindingProcessor.bindings.map { binding -> binding.id })
        }
    }

    @Test
    fun rejectsNonPhysicalOrDuplicateChordControlsBeforeRegistering() {
        val invalid = listOf(KeyCode.ANY_KEY, KeyCode.ANY_MOUSE, KeyCode.UNKNOWN, KeyCode.MOUSE_SCROLL, control)
        for (code in invalid) {
            assertFailsWith<IllegalArgumentException> { input.bindings { onChord("bad", control, code) {} } }
        }
        assertTrue(input.keyboard.bindingProcessor.bindings.isEmpty())
        assertTrue(input.mouse.bindingProcessor.bindings.isEmpty())
    }
}
