package arc.gltest

import org.junit.jupiter.api.Assumptions.abort
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.lwjgl.egl.EGL10
import org.lwjgl.egl.EGL12
import org.lwjgl.egl.EGL14
import org.lwjgl.egl.EGL15
import org.lwjgl.system.MemoryStack

/**
 * Runs in a private pbuffer. On display-less Linux, use EGL_PLATFORM=surfaceless with Mesa.
 * The two compiled copies of this fixture invoke the actual GL and ES backend, respectively.
 */
internal fun withPbuffer(test: () -> Unit) {
    val display = try {
        EGL10.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    } catch (failure: LinkageError) {
        abort("EGL loader is unavailable: ${failure.message}")
    }
    assumeTrue(display != EGL10.EGL_NO_DISPLAY) { "No EGL display; try EGL_PLATFORM=surfaceless on Linux" }
    val version = IntArray(1)
    assumeTrue(EGL10.eglInitialize(display, version, IntArray(1))) { "Cannot initialize EGL display" }
    try {
        createPbuffer(display, test)
    } finally {
        EGL10.eglTerminate(display)
    }
}

/** Creates a distinct current context and surface; the caller owns the initialized EGL display. */
internal fun createPbuffer(display: Long, test: () -> Unit) {
    val api = if (EMBEDDED) EGL14.EGL_OPENGL_ES_API else EGL14.EGL_OPENGL_API
    val renderable = if (EMBEDDED) EGL15.EGL_OPENGL_ES3_BIT else EGL14.EGL_OPENGL_BIT
    assumeTrue(EGL12.eglBindAPI(api)) { "EGL cannot bind the requested graphics API" }
    val config = MemoryStack.stackPush().use { stack ->
        val configs = stack.mallocPointer(1)
        val count = IntArray(1)
        val attributes = intArrayOf(
            EGL10.EGL_SURFACE_TYPE, EGL10.EGL_PBUFFER_BIT,
            EGL12.EGL_RENDERABLE_TYPE, renderable,
            EGL10.EGL_NONE,
        )
        assumeTrue(EGL10.eglChooseConfig(display, attributes, configs, count) && count[0] > 0) { "No matching EGL pbuffer configuration" }
        configs[0]
    }
    val attributes = intArrayOf(EGL10.EGL_WIDTH, 8, EGL10.EGL_HEIGHT, 8, EGL10.EGL_NONE)
    val surface = EGL10.eglCreatePbufferSurface(display, config, attributes)
    assumeTrue(surface != EGL10.EGL_NO_SURFACE) { "No EGL pbuffer surface" }
    try {
        withCurrentContext(display, surface, config, test)
    } finally {
        EGL10.eglDestroySurface(display, surface)
    }
}

private fun withCurrentContext(display: Long, surface: Long, config: Long, test: () -> Unit) {
    val context = EGL10.eglCreateContext(display, config, EGL10.EGL_NO_CONTEXT, contextAttributes())
    assumeTrue(context != EGL10.EGL_NO_CONTEXT) { "No required graphics context" }
    try {
        check(EGL10.eglMakeCurrent(display, surface, surface, context))
        try {
            installCapabilities()
            try {
                test()
            } finally {
                clearCapabilities()
            }
        } finally {
            EGL10.eglMakeCurrent(display, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_SURFACE, EGL10.EGL_NO_CONTEXT)
        }
    } finally {
        EGL10.eglDestroyContext(display, context)
    }
}

internal fun contextAttributes(): IntArray = if (EMBEDDED) {
    intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL10.EGL_NONE)
} else {
    intArrayOf(
        EGL15.EGL_CONTEXT_MAJOR_VERSION, 4,
        EGL15.EGL_CONTEXT_MINOR_VERSION, 1,
        EGL15.EGL_CONTEXT_OPENGL_PROFILE_MASK, EGL15.EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT,
        EGL10.EGL_NONE,
    )
}
