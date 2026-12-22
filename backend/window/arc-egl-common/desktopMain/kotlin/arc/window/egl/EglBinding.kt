package arc.window.egl

import org.lwjgl.egl.EGL10.EGL_DRAW
import org.lwjgl.egl.EGL10.EGL_NO_CONTEXT
import org.lwjgl.egl.EGL10.EGL_NO_DISPLAY
import org.lwjgl.egl.EGL10.EGL_NO_SURFACE
import org.lwjgl.egl.EGL10.EGL_READ
import org.lwjgl.egl.EGL10.eglGetCurrentDisplay
import org.lwjgl.egl.EGL10.eglGetCurrentSurface
import org.lwjgl.egl.EGL10.eglMakeCurrent
import org.lwjgl.egl.EGL14.eglGetCurrentContext

/** Snapshot of one thread's client API binding. Read and draw surfaces need not be the same. */
internal data class EglBinding(val display: Long, val draw: Long, val read: Long, val context: Long) {

    fun bind(fallbackDisplay: Long = display) {
        // Releasing the last current context still requires a valid EGLDisplay in LWJGL.
        val target = if (display == EGL_NO_DISPLAY) fallbackDisplay else display
        checkEgl(eglMakeCurrent(target, draw, read, context), "eglMakeCurrent")
    }

    fun detachIfCurrent() {
        withGlesApi {
            if (eglGetCurrentContext() == context && eglGetCurrentDisplay() == display) {
                checkEgl(eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT), "eglMakeCurrent(unbind)")
            }
        }
    }

    inline fun <T> whileCurrent(action: () -> T): T = withGlesApi {
        val previous = current()
        if (previous == this) {
            action()
        } else {
            bind()
            AutoCloseable { previous.bind(display) }.use { action() }
        }
    }

    companion object {

        fun current() = EglBinding(eglGetCurrentDisplay(), eglGetCurrentSurface(EGL_DRAW), eglGetCurrentSurface(EGL_READ), eglGetCurrentContext())
    }
}
