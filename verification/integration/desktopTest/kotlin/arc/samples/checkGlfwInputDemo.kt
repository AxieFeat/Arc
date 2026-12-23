@file:kotlin.jvm.JvmName("GlfwInputCheckKt")

package arc.samples

import arc.input.CameraControls
import arc.input.KeyCode
import arc.input.WindowInputEngine
import arc.window.KeyboardEvent
import arc.window.OpenGLSurfaceRequest
import arc.window.VulkanSurfaceRequest
import arc.window.Window
import arc.window.WindowHandler
import arc.window.glfw.GLFW
import korlibs.math.geom.Vector2F
import org.lwjgl.glfw.GLFW as Native

/**
 * Exercise the installed callbacks without depending on OS focus or injecting system-wide input.
 */
@Suppress("MagicNumber") // Use fixed inputs and limits for reproducible driver checks.
fun main() {
    for (request in listOf(OpenGLSurfaceRequest(4, 1), VulkanSurfaceRequest)) {
        val factory = checkNotNull(GLFW.factory(request))
        val window = factory.create("S05", object : WindowHandler {}, 320, 240, false)
        window.isHidden = true

        try {
            window.create()
            WindowInputEngine().use { input ->
                input.hook(window)
                CameraControls(input) { window.isShowCursor = !it }.use { controls ->
                    window.checkCallbacks(input, controls)
                }
            }
        } finally {
            window.close()
        }
        check(window.events.listenerCount == 0)
        println("S05 GLFW $request callbacks PASSED")
    }
}

@Suppress("DEPRECATION", "MagicNumber") // Exercise the legacy window API alongside the current input path.
private fun Window.checkCallbacks(input: WindowInputEngine, controls: CameraControls) {
    // GLFW returns the previous callback when replacing it. Restore it before polling.
    val key = checkNotNull(Native.glfwSetKeyCallback(handle, null))
    Native.glfwSetKeyCallback(handle, key)
    val motion = checkNotNull(Native.glfwSetCursorPosCallback(handle, null))
    Native.glfwSetCursorPosCallback(handle, motion)
    val button = checkNotNull(Native.glfwSetMouseButtonCallback(handle, null))
    Native.glfwSetMouseButtonCallback(handle, button)
    val focus = checkNotNull(Native.glfwSetWindowFocusCallback(handle, null))
    Native.glfwSetWindowFocusCallback(handle, focus)

    var received: KeyboardEvent? = null
    events.subscribe {
        if (it is KeyboardEvent) received = it
        false
    }

    pollEvents()
    focus.invoke(handle, true)
    key.invoke(handle, Native.GLFW_KEY_W, 17, Native.GLFW_PRESS, Native.GLFW_MOD_SHIFT or Native.GLFW_MOD_CONTROL)
    button.invoke(handle, Native.GLFW_MOUSE_BUTTON_RIGHT, Native.GLFW_PRESS, 0)
    motion.invoke(handle, 100.0, 100.0)
    motion.invoke(handle, 102.0, 95.0)
    motion.invoke(handle, 109.0, 96.0)
    pollEvents()

    val w = checkNotNull(received)
    check(w.physicalCode == KeyCode.KEY_W.id && w.scanCode == 17 && w.modifiers.shift && w.modifiers.control)
    check(input.keyboard.isPressed(KeyCode.KEY_W) && input.mouse.isPressed(KeyCode.MOUSE_RIGHT))
    check(!input.physicalKeyboard.isPressed(KeyCode.KEY_W) && !input.physicalMouse.isPressed(KeyCode.MOUSE_RIGHT))
    check(controls.read().look == Vector2F(9f, -4f))
    check(controls.read().move == Vector2F(0f, 1f))

    focus.invoke(handle, false)
    pollEvents()
    check(!input.keyboard.isPressed(KeyCode.KEY_W) && !input.mouse.isPressed(KeyCode.MOUSE_RIGHT))
    focus.invoke(handle, true)

    key.invoke(handle, Native.GLFW_KEY_E, 0, Native.GLFW_PRESS, 0)
    key.invoke(handle, Native.GLFW_KEY_E, 0, Native.GLFW_REPEAT, 0)
    key.invoke(handle, Native.GLFW_KEY_E, 0, Native.GLFW_RELEASE, 0)
    pollEvents()
    check(isShowCursor && !controls.read().captured)
}
