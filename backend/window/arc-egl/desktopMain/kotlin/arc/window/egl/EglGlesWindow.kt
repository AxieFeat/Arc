package arc.window.egl

import arc.window.ContextWindow
import arc.window.Window
import arc.window.WindowBackend
import arc.window.WindowHandler
import arc.window.glfw.AbstractGlfwWindow
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.glfw.GLFW.GLFW_CLIENT_API
import org.lwjgl.glfw.GLFW.GLFW_NO_API
import org.lwjgl.glfw.GLFW.glfwWindowHint
import org.lwjgl.glfw.GLFWNativeCocoa.glfwGetCocoaWindow
import org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window
import org.lwjgl.glfw.GLFWNativeX11.glfwGetX11Window
import org.lwjgl.system.Platform

class EglGlesWindow(
    name: String,
    handler: WindowHandler,
    width: Int,
    height: Int,
    isResizable: Boolean
) : AbstractGlfwWindow(name, handler, width, height, isResizable), ContextWindow {

    override val logger = KotlinLogging.logger {}

    override val backend: WindowBackend
        get() = EglWindowBackend

    private val context = EglContext()

    override var isVsync: Boolean
        get() = context.isVsync
        set(value) {
            context.isVsync = value
        }

    override fun configureWindow() {
        glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API)
    }

    override fun attachContext() {
        val nativeWindow = when (Platform.get()) {
            Platform.MACOSX -> NativeEGLBridge.getNativeLayer(glfwGetCocoaWindow(handle))
            Platform.WINDOWS -> glfwGetWin32Window(handle)
            Platform.LINUX -> glfwGetX11Window(handle)
            else -> error("Unsupported platform")
        }

        context.create(nativeWindow)
    }

    override fun prepareFrame(): Boolean {
        if (!super.prepareFrame()) return false
        context.resize(width, height)
        return true
    }

    override fun close() {
        try {
            context.close()
        } finally {
            super.close()
        }
    }

    override fun swapBuffers() = context.swapBuffers()

    object Factory : Window.Factory {

        override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
            return EglGlesWindow(name, handler, width, height, isResizable)
        }
    }
}
