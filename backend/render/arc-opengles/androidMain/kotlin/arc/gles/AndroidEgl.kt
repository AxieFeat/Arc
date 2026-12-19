package arc.gles

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLSurface
import android.view.Surface

/**
 * Owns the display connection and context independently of successive SurfaceView drawables.
 */
class AndroidEgl : AutoCloseable {

    private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var drawable: EGLSurface = EGL14.EGL_NO_SURFACE

    init {
        check(display != EGL14.EGL_NO_DISPLAY)
        checkEgl(EGL14.eglInitialize(display, null, 0, null, 0), "eglInitialize")
        try {
            config = choose()
            val attributes = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, attributes, 0)
            checkEgl(context != EGL14.EGL_NO_CONTEXT, "eglCreateContext")
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    @Suppress("MagicNumber") // These bit counts describe the requested EGL framebuffer.
    private fun choose(): EGLConfig {
        val attributes = intArrayOf(
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_RENDERABLE_TYPE, 0x40,
            EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val count = IntArray(1)
        checkEgl(EGL14.eglChooseConfig(display, attributes, 0, configs, 0, 1, count, 0), "eglChooseConfig")
        return checkNotNull(configs.firstOrNull()) { "No GLES 3 window configuration" }
    }

    fun attach(surface: Surface) {
        check(drawable == EGL14.EGL_NO_SURFACE && context != EGL14.EGL_NO_CONTEXT)
        drawable = EGL14.eglCreateWindowSurface(display, config, surface, intArrayOf(EGL14.EGL_NONE), 0)
        checkEgl(drawable != EGL14.EGL_NO_SURFACE, "eglCreateWindowSurface")
        checkEgl(EGL14.eglMakeCurrent(display, drawable, drawable, context), "eglMakeCurrent")
    }

    fun present(): Boolean {
        if (EGL14.eglSwapBuffers(display, drawable)) return true
        val error = EGL14.eglGetError()
        check(error == EGL14.EGL_CONTEXT_LOST || error == EGL14.EGL_BAD_NATIVE_WINDOW || error == EGL14.EGL_BAD_SURFACE) {
            "eglSwapBuffers failed with 0x${error.toString(16)}"
        }
        return false
    }

    fun detach() {
        if (drawable == EGL14.EGL_NO_SURFACE) return
        EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
        EGL14.eglDestroySurface(display, drawable)
        drawable = EGL14.EGL_NO_SURFACE
    }

    override fun close() {
        detach()
        if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
        context = EGL14.EGL_NO_CONTEXT
        EGL14.eglTerminate(display)
        EGL14.eglReleaseThread()
    }

    private fun checkEgl(success: Boolean, stage: String) {
        check(success) { "$stage failed with 0x${EGL14.eglGetError().toString(16)}" }
    }
}
