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
import org.lwjgl.system.MemoryStack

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
        MemoryStack.stackPush().use { stack ->
            val x = stack.mallocDouble(1)
            val y = stack.mallocDouble(1)
            GLFW.glfwGetCursorPos(handle, x, y)
            cursorX = x[0]
            cursorY = y[0]
        }
        owner.isFocus = GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE

        GLFW.glfwSetWindowPosCallback(handle) { _, x, y -> onMove(x, y) }
        GLFW.glfwSetFramebufferSizeCallback(handle) { _, _, _ -> refreshMetrics() }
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
        events.enqueue(FocusEvent(owner.isFocus, events.nextSequence(), System.nanoTime(), handle))
    }

    private fun onMove(x: Int, y: Int) {
        owner.position = Vector2I(x, y)

        owner.notifyHandler { windowMove(x, y) }
    }

    private fun onCursorMove(handle: Long, x: Double, y: Double) {
        cursorX = x
        cursorY = y
        events.enqueue(PointerMotion(x, y, events.nextSequence(), System.nanoTime(), handle))
    }

    private fun onScroll(handle: Long, xOffset: Double, yOffset: Double) {
        events.enqueue(PointerWheel(cursorX, cursorY, xOffset, yOffset, events.nextSequence(), System.nanoTime(), handle))
    }

    private fun onFocus(handle: Long, focus: Boolean) {
        owner.isFocus = focus
        refreshMetrics()
        events.enqueue(FocusEvent(focus, events.nextSequence(), System.nanoTime(), handle))

        owner.notifyHandler { focus(focus) }
    }

    private fun refreshMetrics() {
        GLFW.glfwGetWindowSize(handle, w, h)
        GLFW.glfwGetFramebufferSize(handle, fw, fh)
        GLFW.glfwGetWindowContentScale(handle, sx, sy)
        val previous = owner.metrics
        val minimized = GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE
        val resized = previous.framebufferWidth != fw[0] || previous.framebufferHeight != fh[0]
        val sameSize = !resized && previous.logicalWidth == w[0] && previous.logicalHeight == h[0]
        val sameScale = previous.scaleX == sx[0] && previous.scaleY == sy[0]
        val sameState = previous.focused == owner.isFocus && previous.minimized == minimized
        val unchanged = sameSize && sameScale && sameState
        if (previous.generation != 0L && unchanged) return

        val next = WindowMetrics(
            w[0], h[0], fw[0], fh[0], sx[0], sy[0], owner.isFocus, minimized,
            previous.generation + 1, previous.safeArea
        )
        owner.width = next.framebufferWidth
        owner.height = next.framebufferHeight
        owner.metrics = next
        events.enqueue(MetricsEvent(next, events.nextSequence(), System.nanoTime(), handle))
        if (resized) owner.notifyHandler { resize(next.framebufferWidth, next.framebufferHeight) }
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
