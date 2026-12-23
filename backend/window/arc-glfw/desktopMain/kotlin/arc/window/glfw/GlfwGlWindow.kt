package arc.window.glfw

import arc.window.ContextWindow
import arc.window.OpenGLSurfaceRequest
import arc.window.Window
import arc.window.WindowHandler
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.glfw.GLFW.GLFW_CONTEXT_VERSION_MAJOR
import org.lwjgl.glfw.GLFW.GLFW_CONTEXT_VERSION_MINOR
import org.lwjgl.glfw.GLFW.GLFW_FALSE
import org.lwjgl.glfw.GLFW.GLFW_OPENGL_CORE_PROFILE
import org.lwjgl.glfw.GLFW.GLFW_OPENGL_FORWARD_COMPAT
import org.lwjgl.glfw.GLFW.GLFW_OPENGL_PROFILE
import org.lwjgl.glfw.GLFW.GLFW_TRUE
import org.lwjgl.glfw.GLFW.glfwMakeContextCurrent
import org.lwjgl.glfw.GLFW.glfwSwapBuffers
import org.lwjgl.glfw.GLFW.glfwSwapInterval
import org.lwjgl.glfw.GLFW.glfwWindowHint
import org.lwjgl.system.Platform

internal class GlfwGlWindow(
    name: String,
    handler: WindowHandler,
    width: Int,
    height: Int,
    isResizable: Boolean,
    private val request: OpenGLSurfaceRequest
) : AbstractGlfwWindow(name, handler, width, height, isResizable), ContextWindow {

    override val logger: KLogger = KotlinLogging.logger {}

    override fun configureWindow() {
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, request.major)
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, request.minor)
        // macOS only exposes a core profile for OpenGL 3.2 and later.
        val hasProfile = request.major > 3 || request.major == 3 && request.minor >= 2
        if (Platform.get() == Platform.MACOSX && hasProfile) {
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE)
            glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE)
        }
    }

    override fun attachContext() {
        glfwMakeContextCurrent(handle)
        glfwSwapInterval(if (isVsync) GLFW_TRUE else GLFW_FALSE)
    }

    override fun swapBuffers() {
        glfwSwapBuffers(handle)
    }

    class Factory(private val request: OpenGLSurfaceRequest) : Window.Factory {

        override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
            return GlfwGlWindow(name, handler, width, height, isResizable, request)
        }
    }
}
