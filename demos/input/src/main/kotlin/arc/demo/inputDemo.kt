package arc.demo

import arc.input.CameraControls
import arc.input.KeyCode
import arc.input.WindowInputEngine
import arc.window.FocusEvent
import arc.window.KeyAction
import arc.window.KeyModifiers
import arc.window.KeySymbol
import arc.window.KeyboardEvent
import arc.window.PointerButton
import arc.window.PointerMotion
import arc.window.WindowEvents
import kotlin.math.sin
import korlibs.math.geom.Vector3F as V

fun main() {
    runDemo {
        val input = own(WindowInputEngine())
        input.hook(app.window)
        val controls = own(CameraControls(input, captured = false))
        val stage = Stage(this)
        camera.subjectKeys = true
        stage.skyTop = 0x327CCD
        stage.horizon = 0xFFEAC1
        stage.radius = 13f
        val plane = biplane()
        val propeller = sculpt {
            ball(origin, 0.14f, 0x242C3B)
            ball(origin, 0.1f, 0x403441, 16, V(1f, 8.5f, 0.5f))
        }
        val gates = sculpt {
            val axis = V(0f, 0f, 1f)
            ring(origin, 2.26f, 0.09f, 0xD54D27, axis)
            repeat(8) { i ->
                ring(origin, 2.26f, 0.095f, 0xFFF0CB, axis, 8, i * TAU / 8, TAU / 16)
            }
        }
        val cloud = sculpt {
            repeat(6) { i ->
                ball(V(i * 0.86f, sin(i * 1.6f) * 0.33f, sin(i * 2.3f)), 1.18f, 0xFFF8EE, 14)
            }
        }
        var lateral = 0f
        var altitude = 0f
        var speed = 2f
        var previous = 0f
        panel.scene("Air rally", "INPUT", "WASD   Fly     Drag   Look")
        panel.slider("Response", speed, 0.5f, 4f) { speed = it }
        panel.animation()
        panel.button("Center aircraft") {
            lateral = 0f
            altitude = 0f
            camera.reset()
        }

        onFrame { time ->
            if (verifying) {
                app.window.events.simulate(frame)
                if (frame == 4) check(speed > 2.5f) { "Pixzel did not receive the response slider gesture" }
            }

            val actions = controls.read()
            if (verifying) check(actions.move.y == if (frame == 1 || frame == 5) 1f else 0f)
            val dt = (time - previous).coerceIn(0f, 0.1f)
            previous = time
            if (!camera.free) {
                lateral = (lateral + actions.move.x * speed * dt).coerceIn(-1.7f, 1.7f)
                altitude = (altitude + actions.move.y * speed * dt).coerceIn(-1.4f, 1.4f)
            }
            val p = V(lateral, altitude + 0.12f * sin(time * 2), 0f)
            val transform = pose(p, roll = (if (camera.free) 0f else -actions.move.x * 0.47f) + 0.12f * sin(time))
            stage.look(0.71f, 0.23f, 8.3f, p)
            stage.render {
                place(plane, transform)
                place(propeller, transform * pose(V(0f, 0f, 1.51f), roll = time * 34f))
                repeat(5) { i ->
                    place(gates, pose(V(0f, 0f, 4f - (i * 6f + time * 1.68f) % 30f)), false)
                }
                repeat(16) { i ->
                    val at = V(sin(i * 1.7f) * 12f, -4.5f + sin(i * 7f), 5f - (i * 2.4f + time * 3f) % 36f)
                    place(cloud, pose(at), false)
                }
            }

            panel.caption = "X ${(lateral * 100).toInt()}    /    Y ${(altitude * 100).toInt()}"
        }
    }
}

private fun Demo.biplane() = sculpt {
    polish = 0.4f
    val red = 0xDC3420
    val yellow = 0xFFB32C
    val black = 0x202C39
    ball(origin, 0.51f, red, 32, V(1f, 0.95f, 3.35f))
    tube(V(0f, 0f, 1.02f), V(0f, 0f, 1.43f), 0.43f, yellow, 0.32f, 36)
    ball(V(0f, 0.42f, -0.02f), 0.32f, 0x23648B, 24, V(0.94f, 1f, 1.8f))
    ball(V(0f, 0.31f, -1.32f), 0.46f, yellow, 20, V(0.19f, 1.3f, 0.84f))
    ball(V(0f, 0f, -1.36f), 0.33f, yellow, 20, V(3f, 0.22f, 1f))
    for (h in listOf(-0.28f, 0.84f)) {
        ball(V(0f, h, 0.31f), 0.54f, red, 32, V(4.5f, 0.16f, 1f))
    }
    for (side in listOf(-1f, 1f)) {
        for (z in listOf(0.1f, 0.51f)) {
            tube(V(side * 1.4f, -0.28f, z), V(side * 1.74f, 0.84f, z), 0.044f, black)
            tube(V(side * 0.3f, 0f, z), V(side * 0.64f, 0.84f, z), 0.036f, yellow)
        }
        val p = V(side * 0.53f, -0.78f, 0.51f)
        tube(origin, p, 0.055f, black)
        ball(p, 0.22f, black, 16, V(0.39f, 1f, 1f))
        ball(p, 0.105f, yellow)
        ball(V(side * 1.72f, 0.88f, 0.31f), 0.23f, 0xFFF2DB, 20, V(1f, 0.1f, 1f))
    }
}

private fun WindowEvents.simulate(frame: Int) {
    when (frame) {
        0, 3 -> enqueue(FocusEvent(true, nextSequence(), 0, 1))
        1, 5 -> enqueue(KeyboardEvent(KeySymbol.UNKNOWN, KeyCode.KEY_W.id, 0, KeyAction.PRESS, KeyModifiers(), nextSequence(), 0, 1))
        2 -> enqueue(FocusEvent(false, nextSequence(), 0, 1))
    }

    drain()
    if (frame != 4) return

    // Exercise the first retained slider in the reference 1024 x 640 viewport.
    enqueue(PointerMotion(180.0, 163.0, nextSequence(), 0, 1))
    for (action in listOf(KeyAction.PRESS, KeyAction.RELEASE)) {
        enqueue(PointerButton(KeyCode.MOUSE_LEFT.id, action, 180.0, 163.0, KeyModifiers(), nextSequence(), 0, 1))
        drain()
        check(!gameplayButtonDown(KeyCode.MOUSE_LEFT.id)) { "UI gesture leaked to gameplay" }
    }
}
