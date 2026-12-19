package arc.samples

import arc.input.CameraControls
import arc.input.KeyCode
import arc.input.WindowInputEngine
import arc.window.KeyAction
import arc.window.KeyboardEvent
import arc.window.PointerWheel
import arc.window.UnicodeCommit
import arc.window.Window
import org.lwjgl.sdl.SDLMouse

internal fun Window.checkTextAndButtons(input: WindowInputEngine, source: SdlEvents) {
    val text = "Ж🌐"
    var commit: String? = null
    var key: KeyboardEvent? = null
    var scroll: PointerWheel? = null
    events.subscribe {
        when (it) {
            is UnicodeCommit -> commit = it.text
            is KeyboardEvent -> key = it
            is PointerWheel -> scroll = it
        }
        false
    }.use {
        events.deferAutomaticDelivery().use {
            source.key(KeyCode.KEY_W, KeyAction.PRESS)
            source.button(true)
            source.wheel()
            source.text(text, ::pollEvents)
            check(commit == null && key == null && scroll == null)
            events.drain()
        }

        check(commit == text && key?.keyName == "ц" && key.modifiers.shift)
        check(scroll?.deltaX == -1.0 && scroll.deltaY == -2.0)
        check(input.keyboard.isPressed(KeyCode.KEY_W) && input.mouse.isPressed(KeyCode.MOUSE_RIGHT))
        source.button(false)
        source.key(KeyCode.KEY_W, KeyAction.RELEASE)
        pollEvents()
        check(!input.keyboard.isPressed(KeyCode.KEY_W) && !input.mouse.isPressed(KeyCode.MOUSE_RIGHT))
    }
}

@Suppress("DEPRECATION") // Exercise the legacy window API alongside the current input path.
internal fun Window.checkCamera(input: WindowInputEngine, source: SdlEvents) {
    val reference = CameraScene(width, height)
    val expected = CameraScenario.record(reference)
    val scene = CameraScene(width, height)
    val captures = mutableListOf<Boolean>()

    CameraControls(input) { captured ->
        isShowCursor = !captured
        check(SDLMouse.SDL_GetWindowRelativeMouseMode(handle) == captured)
        captures.add(captured)
    }.use { controls ->
        val frames = CameraScenario(scene, source::post, ::pollEvents).record(controls)
        check(frames == expected) { "Native SDL actions differ from S05: $frames" }
        check(captures == listOf(true, false, true))
        check(scene.camera.position == reference.camera.position)
        check(scene.camera.ray.direction == reference.camera.ray.direction)
    }
    isShowCursor = true
}
