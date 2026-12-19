package arc.window.glfw

import arc.window.Win32Window
import arc.window.Window
import arc.window.WindowHandler
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.glfw.GLFW.GLFW_CLIENT_API
import org.lwjgl.glfw.GLFW.GLFW_NO_API
import org.lwjgl.glfw.GLFW.glfwWindowHint
import org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window

internal class GlfwWin32Window(
    name: String,
    handler: WindowHandler,
    width: Int,
    height: Int,
    isResizable: Boolean
) : AbstractGlfwWindow(name, handler, width, height, isResizable), Win32Window {

    override val logger: KLogger = KotlinLogging.logger {}
    override var isVsync = true

    override val hwnd: Long
        get() {
            check(handle != 0L)
            return glfwGetWin32Window(handle).also { check(it != 0L) { "GLFW did not provide an HWND" } }
        }

    override fun configureWindow() {
        glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API)
    }

    object Factory : Window.Factory {

        override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
            return GlfwWin32Window(name, handler, width, height, isResizable)
        }
    }
}
