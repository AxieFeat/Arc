package arc.window.glfw

import arc.window.CursorShape
import org.lwjgl.glfw.GLFW

internal class GlfwCursors : AutoCloseable {

    private val cursors = mutableMapOf<CursorShape, Long>()

    fun set(handle: Long, shape: CursorShape) {
        val standard = when (shape) {
            CursorShape.DEFAULT -> {
                GLFW.glfwSetCursor(handle, 0L)
                return
            }
            CursorShape.POINTER -> {
                GLFW.GLFW_HAND_CURSOR
            }
            CursorShape.TEXT -> {
                GLFW.GLFW_IBEAM_CURSOR
            }
            CursorShape.CROSSHAIR -> {
                GLFW.GLFW_CROSSHAIR_CURSOR
            }
            CursorShape.RESIZE_HORIZONTAL -> {
                GLFW.GLFW_HRESIZE_CURSOR
            }
            CursorShape.RESIZE_VERTICAL -> {
                GLFW.GLFW_VRESIZE_CURSOR
            }
        }
        val cursor = cursors.getOrPut(shape) {
            GLFW.glfwCreateStandardCursor(standard).also { check(it != 0L) { "Could not create cursor $shape" } }
        }
        GLFW.glfwSetCursor(handle, cursor)
    }

    override fun close() {
        cursors.values.forEach(GLFW::glfwDestroyCursor)
        cursors.clear()
    }
}
