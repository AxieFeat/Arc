package arc.window.egl

import arc.DriverLifetime
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.egl.EGL10.EGL_ALPHA_SIZE
import org.lwjgl.egl.EGL10.EGL_BLUE_SIZE
import org.lwjgl.egl.EGL10.EGL_DEPTH_SIZE
import org.lwjgl.egl.EGL10.EGL_FALSE
import org.lwjgl.egl.EGL10.EGL_GREEN_SIZE
import org.lwjgl.egl.EGL10.EGL_HEIGHT
import org.lwjgl.egl.EGL10.EGL_WIDTH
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
import org.lwjgl.egl.EGL10.eglQuerySurface
import org.lwjgl.egl.EGL10.eglSwapBuffers
import org.lwjgl.egl.EGL10.eglTerminate
import org.lwjgl.egl.EGL11.eglSwapInterval
import org.lwjgl.egl.EGL12.EGL_RENDERABLE_TYPE
import org.lwjgl.egl.EGL13.EGL_CONTEXT_CLIENT_VERSION
import org.lwjgl.egl.EGL15.EGL_OPENGL_ES3_BIT
import org.lwjgl.egl.EGL14.EGL_DEFAULT_DISPLAY
import org.lwjgl.system.MemoryStack
import java.nio.IntBuffer

/**
 * Owns an EGL context and its surface for a borrowed native window.
 */
class EglContext : AutoCloseable {

    private val logger = KotlinLogging.logger {}
    private val lifetime = DriverLifetime()
    private var width = 0
    private var height = 0
    private var display = EGL_NO_DISPLAY
    private var surface = EGL_NO_SURFACE

    var isVsync: Boolean = true
        set(value) {
            if (value != field && surface != EGL_NO_SURFACE) {
                check(eglSwapInterval(display, if (value) EGL_TRUE else EGL_FALSE)) { "eglSwapInterval failed: ${eglGetError()}" }
            }

            field = value
        }

    fun create(nativeWindow: Long) {
        MemoryStack.stackPush().use { stack ->
            val major = stack.mallocInt(1)
            val minor = stack.mallocInt(1)

            display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
            check(display != EGL_NO_DISPLAY) { "eglGetDisplay failed: ${eglGetError()}" }
            check(eglInitialize(display, major, minor)) { "eglInitialize failed: ${eglGetError()}" }
            lifetime.defer { eglTerminate(display) }

            logger.debug { "Created EGL display. EGL version: ${major[0]}.${minor[0]}" }

            val config = chooseConfig(stack)
            val ctxAttribs = stack.ints(EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE)
            val context = eglCreateContext(display, config, EGL_NO_CONTEXT, ctxAttribs)
            check(context != EGL_NO_CONTEXT) { "eglCreateContext failed: ${eglGetError()}" }
            lifetime.defer { eglDestroyContext(display, context) }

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
        logger.debug { "Created EGL surface ${surface.toString(16)}" }
    }

    private fun chooseConfig(stack: MemoryStack): Long {
        val attributes = stack.ints(
            EGL_RED_SIZE, 8,
            EGL_GREEN_SIZE, 8,
            EGL_BLUE_SIZE, 8,
            EGL_ALPHA_SIZE, 8,
            EGL_DEPTH_SIZE, 24,
            EGL_STENCIL_SIZE, 8,
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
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
        }
    }

    fun resize(width: Int, height: Int) {
        if (this.width == width && this.height == height) return

        // ANGLE may defer resizing the swapchain until the next present.
        MemoryStack.stackPush().use { stack ->
            val w = stack.mallocInt(1)
            val h = stack.mallocInt(1)
            check(eglQuerySurface(display, surface, EGL_WIDTH, w) && eglQuerySurface(display, surface, EGL_HEIGHT, h))
            if (width != w[0] || height != h[0]) swapBuffers()
        }
        this.width = width
        this.height = height
    }

    fun swapBuffers() {
        check(eglSwapBuffers(display, surface)) { "eglSwapBuffers failed: ${eglGetError()}" }
    }

}
