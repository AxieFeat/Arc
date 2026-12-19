package arc.demo

import arc.input.CameraControls
import arc.input.KeyCode
import arc.input.WindowInputEngine
import arc.renderer.ForwardRenderer
import arc.renderer.Material
import arc.util.Color
import arc.window.FocusEvent
import arc.window.KeyAction
import arc.window.KeyModifiers
import arc.window.KeySymbol
import arc.window.KeyboardEvent
import arc.window.WindowEvents
import korlibs.math.geom.Matrix4

private val keys = arrayOf(KeyCode.KEY_W, KeyCode.KEY_A, KeyCode.KEY_S, KeyCode.KEY_D)
fun main() {
    runDemo {
        val idle = Color.of(44, 66, 104)
        val pressed = Color.of(64, 230, 178)
        val pointer = Color.of(255, 170, 61)
        val input = own(WindowInputEngine())
        input.hook(app.window)
        val controls = own(CameraControls(input))
        val renderer = own(ForwardRenderer(context, embedded))
        val tile = rectangle()
        val material = own(Material.unlit())
        val pads = Array(keys.size) { i ->
            val column = if (i == 0) 0 else i - 2
            val row = if (i == 0) 1 else 0
            Matrix4.IDENTITY.translated(-0.55f + column * 0.21f, row * 0.37f - 0.18f, 0f).scaled(0.09f, 0.16f, 1f)
        }

        onFrame {
            if (verifying) app.window.events.simulate(frame)
            val actions = controls.read()
            if (verifying) check(actions.move.y == if (frame == 1 || frame == 5) 1f else 0f)

            val marker = Matrix4.IDENTITY.translated(0.5f + actions.move.x * 0.22f, actions.move.y * 0.39f, 0f)
            renderer.render(Matrix4.IDENTITY) {
                for (i in keys.indices) {
                    draw(tile, material, pads[i], if (input.keyboard.isPressed(keys[i])) pressed else idle)
                }

                draw(tile, material, marker.scaled(0.055f, 0.095f, 1f), pressed)
                draw(tile, material, Matrix4.IDENTITY.translated(x, y, 0f).scaled(0.015f, 0.027f, 1f), pointer)
            }

            title("WASD   /   Move ${actions.move.x}, ${actions.move.y}   /   E toggles look   /   Look ${actions.look.x}, ${actions.look.y}")
        }
    }
}

private fun WindowEvents.simulate(frame: Int) {
    when (frame) {
        0, 3 -> enqueue(FocusEvent(true, nextSequence(), 0, 1))
        1, 5 -> enqueue(KeyboardEvent(KeySymbol.UNKNOWN, KeyCode.KEY_W.id, 0, KeyAction.PRESS, KeyModifiers(), nextSequence(), 0, 1))
        2 -> enqueue(FocusEvent(false, nextSequence(), 0, 1))
    }

    drain()
}
