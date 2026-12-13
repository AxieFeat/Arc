package arc.window.egl

import arc.DriverLifetime
import arc.window.ContextWindow
import arc.window.Window
import arc.window.WindowBackend
import arc.window.WindowHandler
import arc.window.glfw.AbstractGlfwWindow
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.egl.EGL10.EGL_ALPHA_SIZE
import org.lwjgl.egl.EGL10.EGL_BLUE_SIZE
import org.lwjgl.egl.EGL10.EGL_DEPTH_SIZE
import org.lwjgl.egl.EGL10.EGL_FALSE
import org.lwjgl.egl.EGL10.EGL_GREEN_SIZE
import org.lwjgl.egl.EGL10.EGL_NONE
import org.lwjgl.egl.EGL10.EGL_NO_CONTEXT
import org.lwjgl.egl.EGL10.EGL_NO_DISPLAY
import org.lwjgl.egl.EGL10.EGL_NO_SURFACE
import org.lwjgl.egl.EGL10.EGL_RED_SIZE
import org.lwjgl.egl.EGL10.EGL_STENCIL_SIZE
import org.lwjgl.egl.EGL10.EGL_SURFACE_TYPE
import org.lwjgl.egl.EGL10.EGL_TRUE
import org.lwjgl.egl.EGL10.EGL_WINDOW_BIT
import org.lwjgl.egl.EGL10.eglChooseConfig
import org.lwjgl.egl.EGL10.eglCreateContext
import org.lwjgl.egl.EGL10.eglCreateWindowSurface
import org.lwjgl.egl.EGL10.eglDestroyContext
import org.lwjgl.egl.EGL10.eglDestroySurface
import org.lwjgl.egl.EGL10.eglGetDisplay
import org.lwjgl.egl.EGL10.eglGetError
import org.lwjgl.egl.EGL10.eglInitialize
import org.lwjgl.egl.EGL10.eglMakeCurrent
import org.lwjgl.egl.EGL10.eglSwapBuffers
import org.lwjgl.egl.EGL10.eglTerminate
import org.lwjgl.egl.EGL11.eglSwapInterval
import org.lwjgl.egl.EGL12.EGL_RENDERABLE_TYPE
import org.lwjgl.egl.EGL13.EGL_CONTEXT_CLIENT_VERSION
import org.lwjgl.egl.EGL13.EGL_OPENGL_ES2_BIT
import org.lwjgl.egl.EGL14.EGL_DEFAULT_DISPLAY
import org.lwjgl.glfw.GLFW.GLFW_CLIENT_API
import org.lwjgl.glfw.GLFW.GLFW_NO_API
import org.lwjgl.glfw.GLFW.glfwWindowHint
import org.lwjgl.glfw.GLFWNativeCocoa.glfwGetCocoaWindow
import org.lwjgl.glfw.GLFWNativeWin32.glfwGetWin32Window
import org.lwjgl.glfw.GLFWNativeX11.glfwGetX11Window
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.Platform
import java.nio.IntBuffer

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

    private val lifetime = DriverLifetime()
    private var display = EGL_NO_DISPLAY
    private var surface = EGL_NO_SURFACE

    override var isVsync: Boolean = true
        set(value) {
            if (value != field && surface != EGL_NO_SURFACE) {
                eglSwapInterval(display, if (value) EGL_TRUE else EGL_FALSE)
            }

            field = value
        }

    override fun configureWindow() {
        glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API)
    }

    override fun attachContext() {
        MemoryStack.stackPush().use { stack ->
            val major = stack.mallocInt(1)
            val minor = stack.mallocInt(1)

            display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
            check(display != EGL_NO_DISPLAY) { "eglGetDisplay failed: ${eglGetError()}" }
            check(eglInitialize(display, major, minor)) { "eglInitialize failed: ${eglGetError()}" }
            lifetime.defer { eglTerminate(display) }

            logger.debug { "Created EGL display. EGL version: ${major[0]}.${minor[0]}" }

            val config = chooseConfig(stack)
            val ctxAttribs = stack.ints(EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE)
            val context = eglCreateContext(display, config, EGL_NO_CONTEXT, ctxAttribs)
            check(context != EGL_NO_CONTEXT) { "eglCreateContext failed: ${eglGetError()}" }
            lifetime.defer { eglDestroyContext(display, context) }

            val nativeWindow = when (Platform.get()) {
                Platform.MACOSX -> NativeEGLBridge.getNativeLayer(glfwGetCocoaWindow(handle))
                Platform.WINDOWS -> glfwGetWin32Window(handle)
                Platform.LINUX -> glfwGetX11Window(handle)
                else -> error("Unsupported platform")
            }

            surface = eglCreateWindowSurface(display, config, nativeWindow, null as IntBuffer?)

            check(surface != EGL_NO_SURFACE) {
                "eglCreateWindowSurface failed: 0x${eglGetError().toString(16)}"
            }
            lifetime.defer { eglDestroySurface(display, surface) }

            check(eglMakeCurrent(display, surface, surface, context)) {
                "eglMakeCurrent failed: ${eglGetError()}"
            }
            lifetime.defer { eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT) }
            if (!isVsync) eglSwapInterval(display, EGL_FALSE)
        }
        logger.debug { "Created EGL surface ${surface.toString(16)} via GLFW" }
    }

    private fun chooseConfig(stack: MemoryStack): Long {
        val attributes = stack.ints(
            EGL_RED_SIZE, 8,
            EGL_GREEN_SIZE, 8,
            EGL_BLUE_SIZE, 8,
            EGL_ALPHA_SIZE, 8,
            EGL_DEPTH_SIZE, 24,
            EGL_STENCIL_SIZE, 8,
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
            EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
            EGL_NONE
        )
        val count = stack.mallocInt(1)
        val configs = stack.mallocPointer(1)

        check(eglChooseConfig(display, attributes, configs, count)) { "eglChooseConfig failed: ${eglGetError()}" }
        check(count[0] != 0) { "No suitable EGL config found" }
        return configs[0]
    }

    override fun close() {
        try {
            lifetime.close()
        } finally {
            surface = EGL_NO_SURFACE
            display = EGL_NO_DISPLAY
            super.close()
        }
    }

    override fun swapBuffers() {
        eglSwapBuffers(display, surface)
    }

    object Factory : Window.Factory {
        override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
            return EglGlesWindow(name, handler, width, height, isResizable)
        }
    }
}
