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

    private val handlers = ArrayDeque<() -> Unit>()
    private var delivering = false
    private var owner: Thread? = null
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
            owner = Thread.currentThread()
        } else {
            checkThread()
        }
        users++
    }

    fun checkThread() {
        check(owner === Thread.currentThread()) { "GLFW belongs to the window thread" }
    }

    fun release() {
        checkThread()
        if (--users != 0) return

        handlers.clear()
        try {
            glfwTerminate()
        } finally {
            owner = null
            restoreCallback()
        }
    }

    fun deferHandler(callback: () -> Unit) {
        handlers.addLast(callback)
    }

    fun deliverHandlers() {
        if (delivering) return
        delivering = true
        try {
            while (handlers.isNotEmpty()) {
                handlers.removeFirst()()
            }
        } finally {
            delivering = false
        }
    }

    private fun restoreCallback() {
        glfwSetErrorCallback(previous)
        previous = null
        callback?.close()
        callback = null
    }
}
