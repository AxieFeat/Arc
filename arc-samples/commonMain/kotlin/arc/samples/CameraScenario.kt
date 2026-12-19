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
import arc.window.WindowEvent
import arc.window.WindowEvents

/**
 * Feed a deterministic sequence through the same bindings as the interactive scene.
 */
@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal class CameraScenario(
    private val scene: CameraScene,
    private val post: (WindowEvent) -> Unit,
    private val poll: () -> Unit
) {

    private var sequence = 0L
    private val frames = mutableListOf<CameraFrame>()
    private val time get() = frames.size * STEP

    fun record(controls: CameraControls): List<CameraFrame> {
        move(controls)
        look(controls)
        loseFocus(controls)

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
        post(FocusEvent(false, ++sequence, time, WINDOW))
        tick(controls)

        post(FocusEvent(true, ++sequence, time, WINDOW))
        key(KeyCode.KEY_W, KeyAction.REPEAT)
        motion(800.0, 500.0)
        tick(controls)
    }

    private fun key(code: KeyCode, action: KeyAction) {
        post(KeyboardEvent(KeySymbol.UNKNOWN, code.id, 0, action, KeyModifiers(), ++sequence, time, WINDOW))
    }

    private fun motion(x: Double, y: Double) {
        post(PointerMotion(x, y, ++sequence, time, WINDOW))
    }

    private fun tick(controls: CameraControls) {
        poll()
        val actions = controls.read()
        frames.add(CameraFrame(STEP, actions))
        scene.step(actions, STEP / 1_000_000_000f)
    }

    companion object {

        private const val WINDOW = 1L
        private const val STEP = 100_000_000L

        fun record(scene: CameraScene): List<CameraFrame> {
            WindowEvents().use { events ->
                val scenario = CameraScenario(scene, events::enqueue, events::drainAutomatically)
                val result = WindowInputEngine().use { input ->
                    input.hook(events)
                    CameraControls(input).use(scenario::record)
                }
                check(events.listenerCount == 0)
                return result
            }
        }
    }
}
