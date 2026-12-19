package arc.window.glfw

import arc.window.FocusEvent
import arc.window.KeyAction
import arc.window.KeyModifiers
import arc.window.KeyboardEvent
import arc.window.MetricsEvent
import arc.window.PointerBoundary
import arc.window.PointerButton
import arc.window.PointerMotion
import arc.window.PointerWheel
import arc.window.UnicodeCommit
import arc.window.WindowMetrics
import korlibs.math.geom.Vector2I
import org.lwjgl.glfw.GLFW

internal class GlfwCallbacks(private val owner: AbstractGlfwWindow, private val handle: Long) {

    private val events get() = owner.events
    private var cursorX = 0.0
    private var cursorY = 0.0

    private val w = IntArray(1)
    private val h = IntArray(1)
    private val fw = IntArray(1)
    private val fh = IntArray(1)
    private val sx = FloatArray(1)
    private val sy = FloatArray(1)

    fun register() {
        GLFW.glfwSetWindowPosCallback(handle) { _, x, y -> onMove(x, y) }
        GLFW.glfwSetFramebufferSizeCallback(handle) { _, width, height -> onResize(width, height) }
        GLFW.glfwSetWindowFocusCallback(handle, ::onFocus)
        GLFW.glfwSetCursorPosCallback(handle, ::onCursorMove)
        GLFW.glfwSetScrollCallback(handle, ::onScroll)
        GLFW.glfwSetCursorEnterCallback(handle) { window, entered ->
            events.enqueue(PointerBoundary(entered, events.nextSequence(), System.nanoTime(), window))
        }
        GLFW.glfwSetWindowSizeCallback(handle) { _, _, _ -> refreshMetrics() }
        GLFW.glfwSetWindowContentScaleCallback(handle) { _, _, _ -> refreshMetrics() }
        GLFW.glfwSetWindowIconifyCallback(handle) { _, _ -> refreshMetrics() }
        GLFW.glfwSetKeyCallback(handle) { _, key, scan, action, mods ->
            val name = if (key == GLFW.GLFW_KEY_UNKNOWN) null else GLFW.glfwGetKeyName(key, scan)
            events.enqueue(
                KeyboardEvent(
                    GlfwKeys.symbol(key, name), GlfwKeys.key(key).id, scan, keyAction(action), modifiers(mods),
                    events.nextSequence(), System.nanoTime(), handle, name
                )
            )
        }
        GLFW.glfwSetMouseButtonCallback(handle) { _, button, action, mods ->
            events.enqueue(
                PointerButton(
                    GlfwKeys.button(button).id, keyAction(action), cursorX, cursorY, modifiers(mods),
                    events.nextSequence(), System.nanoTime(), handle
                )
            )
        }
        GLFW.glfwSetCharCallback(handle) { _, codepoint ->
            events.enqueue(UnicodeCommit(String(Character.toChars(codepoint)), events.nextSequence(), System.nanoTime(), handle))
        }
        refreshMetrics()
    }

    private fun onMove(x: Int, y: Int) {
        owner.position = Vector2I(x, y)

        owner.handler.windowMove(x, y)
    }

    private fun onCursorMove(handle: Long, x: Double, y: Double) {
        cursorX = x
        cursorY = y
        events.enqueue(PointerMotion(x, y, events.nextSequence(), System.nanoTime(), handle))
    }

    private fun onScroll(handle: Long, xOffset: Double, yOffset: Double) {
        events.enqueue(PointerWheel(cursorX, cursorY, xOffset, yOffset, events.nextSequence(), System.nanoTime(), handle))
    }

    private fun onResize(width: Int, height: Int) {
        owner.width = width
        owner.height = height
        refreshMetrics()

        owner.handler.resize(width, height)
    }

    private fun onFocus(handle: Long, focus: Boolean) {
        owner.isFocus = focus
        refreshMetrics()
        events.enqueue(FocusEvent(focus, events.nextSequence(), System.nanoTime(), handle))

        owner.handler.focus(focus)
    }

    fun refreshMetrics() {
        GLFW.glfwGetWindowSize(handle, w, h)
        GLFW.glfwGetFramebufferSize(handle, fw, fh)
        GLFW.glfwGetWindowContentScale(handle, sx, sy)
        owner.width = fw[0]
        owner.height = fh[0]
        owner.metrics = WindowMetrics(
            w[0], h[0], fw[0], fh[0], sx[0], sy[0], owner.isFocus, GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE,
            owner.metrics.generation + 1
        )
        events.enqueue(MetricsEvent(owner.metrics, events.nextSequence(), System.nanoTime(), handle))
    }

    companion object {

        private fun keyAction(action: Int) = when (action) {
            GLFW.GLFW_PRESS -> KeyAction.PRESS
            GLFW.GLFW_REPEAT -> KeyAction.REPEAT
            else -> KeyAction.RELEASE
        }

        private fun modifiers(mods: Int) = KeyModifiers(
            mods and GLFW.GLFW_MOD_SHIFT != 0, mods and GLFW.GLFW_MOD_CONTROL != 0, mods and GLFW.GLFW_MOD_ALT != 0, mods and GLFW.GLFW_MOD_SUPER != 0
        )
    }
}
