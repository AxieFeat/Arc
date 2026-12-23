package arc.demo

import arc.input.KeyCode
import arc.window.FocusEvent
import arc.window.KeyAction
import arc.window.KeyModifiers
import arc.window.KeySymbol
import arc.window.KeyboardEvent
import arc.window.PointerButton
import arc.window.PointerMotion
import arc.window.PointerWheel
import arc.window.WindowEvents
import korlibs.math.geom.Vector3F
import pixzel.Ui
import pixzel.component.Button
import pixzel.component.Element
import pixzel.component.Slider
import pixzel.surface.Vec2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Exercise the retained widgets through the same physical IDs as the window drivers.
 * The probe is only installed for the hidden verifyControls tasks.
 */
internal class PanelProbe(private val events: WindowEvents) {

    private var frame = 0
    private var width = 0
    private var height = 0
    private var distance = 0f
    private var stepLength = 0f
    private var player = false
    private var previous = Vector3F(0f, 0f, 0f)

    fun step(view: Ui, camera: SceneCamera, output: SceneOutput) {
        if (frame++ == 0) return
        val elements = view.root.children.first { it.id == "settings" }.children
        val button = elements.filterIsInstance<Button>().last()
        val slider = elements.filterIsInstance<Slider>().last()
        val scale = view.settings.uiScale
        when (frame) {
            2 -> {
                width = output.width
                height = output.height
                events.enqueue(FocusEvent(true, events.nextSequence(), 0, 1))
                player = camera.player
                if (player) click(button.point(scale))
                val title = elements[1].point(scale)
                click(title)
                val from = slider.point(scale)
                gesture(from, slider.point(scale, 0.02f))
                check(output.percent == 50) { "Render scale drag failed: ${output.percent}" }
                check(!camera.player && !camera.free) { "Expected orbit mode" }
            }
            3 -> {
                check(output.scaled && output.width == (width * 0.5f).roundToInt() && output.height == (height * 0.5f).roundToInt())
                previous = camera.backward
                distance = camera.orbitDistance
                // A leaked wheel event over the panel would reverse the zoom.
                scroll(elements[1].point(scale), -2.0)
                scroll(Vec2(510f, 316f), 1.0)
                gesture(Vec2(510f, 316f), Vec2(646f, 275f), panel = false)
            }
            4 -> {
                check(camera.orbitDistance < distance) { "Orbit zoom failed" }
                check((camera.backward - previous).lengthSquared > 0.01f) { "Orbit drag failed" }
                click(button.point(scale))
                check(camera.free) { "Camera button did not enable flight" }
                previous = camera.eye
            }
            5 -> {
                key(KeyCode.KEY_W, KeyAction.PRESS)
                gesture(Vec2(646f, 275f), Vec2(600f, 310f), panel = false)
            }
            6 -> {
                stepLength = sqrt((camera.eye - previous).lengthSquared)
                check(stepLength > 0f) { "Free flight did not move" }
                previous = camera.eye
                click(slider.point(scale, 0.5f))
                check(!events.gameplayKeyDown(KeyCode.KEY_W.id)) { "Slider focus did not mask held movement" }
                key(KeyCode.KEY_W, KeyAction.RELEASE)
                key(KeyCode.KEY_E, KeyAction.PRESS)
                key(KeyCode.KEY_LSHIFT, KeyAction.PRESS)
                check(output.percent == 125) { "Render scale click failed" }
            }
            7 -> {
                check(output.width == (width * 1.25f).roundToInt() && output.height == (height * 1.25f).roundToInt())
                key(KeyCode.KEY_E, KeyAction.RELEASE)
                key(KeyCode.KEY_LSHIFT, KeyAction.RELEASE)
                check(camera.eye.y - previous.y > stepLength * 3f) { "Accelerated climb failed" }
                click(slider.point(scale, 0.98f))
                check(output.percent == 200) { "Maximum render scale unavailable" }
            }
            8 -> {
                check(output.width == width * 2 && output.height == height * 2)
                val at = button.point(scale)
                tap(KeyCode.KEY_H)
                gesture(at, at, panel = false)
                check(camera.free) { "Hidden controls consumed a click" }
                tap(KeyCode.KEY_H)
                tap(KeyCode.KEY_F)
                check(!camera.free && camera.player == player) { "F did not restore the initial mode" }
                click(slider.point(scale, 0.34f))
            }
            9 -> {
                check(!output.scaled) { "Native resolution was not restored" }
                println("Verified Pixzel gestures, orbit, free flight and render scale")
            }
        }
    }

    private fun Element.point(scale: Float, x: Float = 0.5f): Vec2 {
        val bounds = surface.bounds
        val point = surface.toRoot(Vec2(bounds.width * x, bounds.height * 0.5f))
        return Vec2(point.x * scale, point.y * scale)
    }

    private fun tap(code: KeyCode) {
        key(code, KeyAction.PRESS)
        key(code, KeyAction.RELEASE)
    }

    private fun key(code: KeyCode, action: KeyAction) {
        events.enqueue(KeyboardEvent(KeySymbol.UNKNOWN, code.id, 0, action, KeyModifiers(), events.nextSequence(), 0, 1))
        events.drain()
    }

    private fun scroll(at: Vec2, delta: Double) {
        events.enqueue(PointerWheel(at.x.toDouble(), at.y.toDouble(), 0.0, delta, events.nextSequence(), 0, 1))
        events.drain()
    }

    private fun click(at: Vec2) {
        gesture(at, at)
    }

    private fun gesture(from: Vec2, to: Vec2, panel: Boolean = true) {
        val button = KeyCode.MOUSE_LEFT.id
        events.enqueue(PointerMotion(from.x.toDouble(), from.y.toDouble(), events.nextSequence(), 0, 1))
        send(button, from, KeyAction.PRESS)
        check(events.gameplayButtonDown(button) != panel) { "Pointer routing failed at $from" }
        events.enqueue(PointerMotion(to.x.toDouble(), to.y.toDouble(), events.nextSequence(), 0, 1))
        send(button, to, KeyAction.RELEASE)
        check(!events.gameplayButtonDown(button))
    }

    private fun send(button: Int, at: Vec2, action: KeyAction) {
        events.enqueue(PointerButton(button, action, at.x.toDouble(), at.y.toDouble(), KeyModifiers(), events.nextSequence(), 0, 1))
        events.drain()
    }
}
