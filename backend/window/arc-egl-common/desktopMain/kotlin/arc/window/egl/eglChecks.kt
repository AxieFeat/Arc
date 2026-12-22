package arc.window.egl

import org.lwjgl.egl.EGL10.eglGetError
import org.lwjgl.egl.EGL12.EGL_OPENGL_ES_API
import org.lwjgl.egl.EGL12.eglBindAPI
import org.lwjgl.egl.EGL12.eglQueryAPI

internal fun checkEgl(success: Boolean, operation: String) {
    check(success) { "$operation failed: 0x${eglGetError().toString(16)}" }
}

/** Select GLES only for this native operation, preserving the caller's EGL API selection. */
internal inline fun <T> withGlesApi(action: () -> T): T {
    val previous = eglQueryAPI()
    if (previous == EGL_OPENGL_ES_API) return action()

    checkEgl(eglBindAPI(EGL_OPENGL_ES_API), "eglBindAPI(GLES)")
    return AutoCloseable { checkEgl(eglBindAPI(previous), "eglBindAPI(restore)") }.use { action() }
}
