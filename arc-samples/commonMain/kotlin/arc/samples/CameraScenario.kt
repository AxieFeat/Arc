package arc.samples

import arc.input.CameraControls
import arc.input.KeyCode
import arc.input.WindowInputEngine
import arc.window.FocusEvent
import arc.window.KeyAction
import arc.window.KeyModifiers
import arc.window.KeySymbol
import arc.window.KeyboardEvent
import arc.window.PointerMotion
import arc.window.WindowEvents

/**
 * Feed a deterministic sequence through the same bindings as the interactive scene.
 */
@Suppress("MagicNumber")
internal class CameraScenario(private val scene: CameraScene) {

    private val events = WindowEvents()
    private val frames = mutableListOf<CameraFrame>()
    private val time get() = frames.size * STEP

    fun record(): List<CameraFrame> {
        events.use {
            WindowInputEngine().use { input ->
                input.hook(events)
                CameraControls(input).use { controls ->
                    move(controls)
                    look(controls)
                    loseFocus(controls)
                }
            }
            check(events.listenerCount == 0)
        }

        return frames
    }

    private fun move(controls: CameraControls) {
        key(KeyCode.KEY_W, KeyAction.PRESS)
        tick(controls)
        tick(controls)
        key(KeyCode.KEY_W, KeyAction.RELEASE)

        for (code in listOf(KeyCode.KEY_A, KeyCode.KEY_S, KeyCode.KEY_D)) {
            key(code, KeyAction.PRESS)
            tick(controls)
            key(code, KeyAction.RELEASE)
        }

        tick(controls)
    }

    private fun look(controls: CameraControls) {
        motion(100.0, 200.0)
        tick(controls)
        motion(112.0, 194.0)
        motion(120.0, 192.0)
        tick(controls)

        key(KeyCode.KEY_E, KeyAction.PRESS)
        key(KeyCode.KEY_E, KeyAction.REPEAT)
        key(KeyCode.KEY_E, KeyAction.RELEASE)
        motion(800.0, 900.0)
        motion(0.0, 0.0)
        tick(controls)

        key(KeyCode.KEY_E, KeyAction.PRESS)
        key(KeyCode.KEY_E, KeyAction.RELEASE)
        motion(400.0, 300.0)
        tick(controls)
    }

    private fun loseFocus(controls: CameraControls) {
        key(KeyCode.KEY_W, KeyAction.PRESS)
        motion(100.0, 100.0)
        events.enqueue(FocusEvent(false, events.nextSequence(), time, WINDOW))
        tick(controls)

        events.enqueue(FocusEvent(true, events.nextSequence(), time, WINDOW))
        key(KeyCode.KEY_W, KeyAction.REPEAT)
        motion(800.0, 500.0)
        tick(controls)
    }

    private fun key(code: KeyCode, action: KeyAction) {
        events.enqueue(KeyboardEvent(KeySymbol.UNKNOWN, code.id, 0, action, KeyModifiers(), events.nextSequence(), time, WINDOW))
    }

    private fun motion(x: Double, y: Double) {
        events.enqueue(PointerMotion(x, y, events.nextSequence(), time, WINDOW))
    }

    private fun tick(controls: CameraControls) {
        events.drainAutomatically()
        val actions = controls.read()
        frames.add(CameraFrame(STEP, actions))
        scene.step(actions, STEP / 1_000_000_000f)
    }

    companion object {

        private const val WINDOW = 1L
        private const val STEP = 100_000_000L
    }
}
