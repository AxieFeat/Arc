package arc.window.egl

import org.lwjgl.egl.EGL10.EGL_NOT_INITIALIZED
import org.lwjgl.egl.EGL10.EGL_NO_DISPLAY
import org.lwjgl.egl.EGL10.EGL_VERSION
import org.lwjgl.egl.EGL10.eglGetDisplay
import org.lwjgl.egl.EGL10.eglGetError
import org.lwjgl.egl.EGL10.eglInitialize
import org.lwjgl.egl.EGL10.eglQueryString
import org.lwjgl.egl.EGL10.eglTerminate
import org.lwjgl.egl.EGL14.EGL_DEFAULT_DISPLAY
import java.nio.IntBuffer

/** eglInitialize is not reference counted. Terminating a display invalidates *all* its contexts and surfaces. */
internal object EglDisplays {

    private class Entry(val owned: Boolean, var users: Int = 1)

    private val entries = mutableMapOf<Long, Entry>()

    @Synchronized
    fun acquire(): Long {
        val display = eglGetDisplay(EGL_DEFAULT_DISPLAY)
        check(display != EGL_NO_DISPLAY) { "No default EGL display is available" }
        val entry = entries[display]
        if (entry != null) {
            entry.users++
            return display
        }

        // A host which initialized EGL before Arc retains ownership of its display.
        val owned = eglQueryString(display, EGL_VERSION) == null
        if (owned) {
            val error = eglGetError()
            check(error == EGL_NOT_INITIALIZED) { "eglQueryString(EGL_VERSION) failed: 0x${error.toString(16)}" }
            checkEgl(eglInitialize(display, null as IntBuffer?, null), "eglInitialize")
        }
        entries[display] = Entry(owned)
        return display
    }

    @Synchronized
    fun release(display: Long) {
        val entry = checkNotNull(entries[display]) { "EGL display has no owner" }
        if (--entry.users != 0) return

        entries.remove(display)
        if (entry.owned) checkEgl(eglTerminate(display), "eglTerminate")
    }
}
