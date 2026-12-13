package arc.window.glfw

import arc.window.WindowException
import org.lwjgl.glfw.GLFW.glfwInit
import org.lwjgl.glfw.GLFW.glfwSetErrorCallback
import org.lwjgl.glfw.GLFW.glfwTerminate
import org.lwjgl.glfw.GLFWErrorCallback
import org.lwjgl.system.MemoryUtil

/**
 * GLFW initialization and the error callback are shared by all windows on the main thread.
 */
internal object GlfwRuntime {

    private var users = 0
    private var previous: GLFWErrorCallback? = null
    private var callback: GLFWErrorCallback? = null

    fun acquire() {
        if (users == 0) {
            val error = GLFWErrorCallback.create { code, text ->
                throw WindowException("GLFW error $code: ${MemoryUtil.memUTF8(text)}")
            }
            try {
                previous = glfwSetErrorCallback(error)
                callback = error
                if (!glfwInit()) throw WindowException("Unable to initialize GLFW")
            } catch (failure: Throwable) {
                if (callback != null) restoreCallback() else error.close()
                throw failure
            }
        }
        users++
    }

    fun release() {
        check(users > 0) { "GLFW is not initialized" }
        if (--users != 0) return

        try {
            glfwTerminate()
        } finally {
            restoreCallback()
        }
    }

    private fun restoreCallback() {
        glfwSetErrorCallback(previous)
        previous = null
        callback?.close()
        callback = null
    }
}
