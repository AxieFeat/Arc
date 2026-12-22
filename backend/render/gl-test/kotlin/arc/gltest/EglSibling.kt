package arc.gltest

import org.junit.jupiter.api.Assumptions.assumeTrue
import org.lwjgl.egl.EGL10 as EGL
import org.lwjgl.egl.EGL14
import org.lwjgl.system.MemoryStack

/** Two independent native contexts on the same thread and pbuffer; retains each original LWJGL capabilities object. */
internal class EglSibling : AutoCloseable {

    private val display = EGL.eglGetCurrentDisplay()
    private val first = EGL14.eglGetCurrentContext()
    private val draw = EGL.eglGetCurrentSurface(EGL.EGL_DRAW)
    private val read = EGL.eglGetCurrentSurface(EGL.EGL_READ)

    private val restoreFirst = savedCapabilities()
    private var restoreSecond: (() -> Unit)? = null
    private val second = EGL.eglCreateContext(display, config(), EGL.EGL_NO_CONTEXT, contextAttributes()).also {
        assumeTrue(it != EGL.EGL_NO_CONTEXT) { "Cannot create a second unshared EGL context" }
    }

    private fun config(): Long {
        val attribute = IntArray(1)
        check(EGL.eglQueryContext(display, first, EGL.EGL_CONFIG_ID, attribute))
        return MemoryStack.stackPush().use { stack ->
            val list = stack.mallocPointer(1)
            val count = IntArray(1)
            check(EGL.eglChooseConfig(display, intArrayOf(EGL.EGL_CONFIG_ID, attribute[0], EGL.EGL_NONE), list, count))
            check(count[0] > 0)
            list[0]
        }
    }

    fun selectFirst() {
        check(EGL.eglMakeCurrent(display, draw, read, first))
        restoreFirst()
    }

    fun selectSecond() {
        check(EGL.eglMakeCurrent(display, draw, read, second))
        val restore = restoreSecond
        if (restore == null) {
            installCapabilities()
            restoreSecond = savedCapabilities()
        } else {
            restore()
        }
    }

    override fun close() {
        try {
            selectSecond()
            NativeContext.releaseCurrent()
        } finally {
            try {
                selectFirst()
            } finally {
                EGL.eglDestroyContext(display, second)
            }
        }
    }
}
