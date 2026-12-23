package arc.samples

import arc.input.KeyCode
import arc.input.WindowInputEngine
import arc.window.KeyAction
import arc.window.KeyModifiers
import arc.window.KeySymbol
import arc.window.KeyboardEvent
import arc.window.PointerButton
import arc.window.PointerMotion
import arc.window.WindowEvents
import korlibs.math.geom.Vector2F
import kotlin.test.AfterTest

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
abstract class WindowInputFixture {

    protected val events = WindowEvents()
    protected val input = WindowInputEngine().apply { hook(events) }
    protected val zero = Vector2F(0f, 0f)

    @AfterTest
    fun close() {
        events.close()
        input.close()
    }

    protected fun key(code: KeyCode, action: KeyAction) =
        KeyboardEvent(KeySymbol.UNKNOWN, code.id, 0, action, KeyModifiers(), events.nextSequence(), 0, 1)

    protected fun button(action: KeyAction) =
        PointerButton(KeyCode.MOUSE_LEFT.id, action, 0.0, 0.0, KeyModifiers(), events.nextSequence(), 0, 1)

    protected fun motion(x: Double) {
        events.enqueue(PointerMotion(x, 0.0, events.nextSequence(), 0, 1))
    }
}
