package arc.window.egl

import arc.DriverLifetime
import org.lwjgl.egl.EGL10.EGL_ALPHA_SIZE
import org.lwjgl.egl.EGL10.EGL_BLUE_SIZE
import org.lwjgl.egl.EGL10.EGL_DEPTH_SIZE
import org.lwjgl.egl.EGL10.EGL_FALSE
import org.lwjgl.egl.EGL10.EGL_GREEN_SIZE
import org.lwjgl.egl.EGL10.EGL_HEIGHT
import org.lwjgl.egl.EGL10.EGL_NONE
import org.lwjgl.egl.EGL10.EGL_NO_CONTEXT
import org.lwjgl.egl.EGL10.EGL_NO_SURFACE
import org.lwjgl.egl.EGL10.EGL_PBUFFER_BIT
import org.lwjgl.egl.EGL10.EGL_RED_SIZE
import org.lwjgl.egl.EGL10.EGL_STENCIL_SIZE
import org.lwjgl.egl.EGL10.EGL_SURFACE_TYPE
import org.lwjgl.egl.EGL10.EGL_TRUE
import org.lwjgl.egl.EGL10.EGL_WIDTH
import org.lwjgl.egl.EGL10.EGL_WINDOW_BIT
import org.lwjgl.egl.EGL10.eglChooseConfig
import org.lwjgl.egl.EGL10.eglCreateContext
import org.lwjgl.egl.EGL10.eglCreatePbufferSurface
import org.lwjgl.egl.EGL10.eglCreateWindowSurface
import org.lwjgl.egl.EGL10.eglDestroyContext
import org.lwjgl.egl.EGL10.eglDestroySurface
import org.lwjgl.egl.EGL10.eglQuerySurface
import org.lwjgl.egl.EGL10.eglSwapBuffers
import org.lwjgl.egl.EGL11.eglSwapInterval
import org.lwjgl.egl.EGL12.EGL_RENDERABLE_TYPE
import org.lwjgl.egl.EGL13.EGL_CONTEXT_CLIENT_VERSION
import org.lwjgl.egl.EGL15.EGL_OPENGL_ES3_BIT
import org.lwjgl.system.MemoryStack
import java.nio.IntBuffer

/**
 * Owns one GLES 3 context and one EGL surface. Create, use and close on the same thread.
 * Arc-owned default displays stay initialized until their last context closes. If another host
 * initialized the display first, the host must keep it alive and remains responsible for terminating it.
 * Creating a context makes it current for GLES rendering; failed creation rolls back this instance.
 */
class EglContext : AutoCloseable {

    private val lifetime = DriverLifetime()
    private var owner: Thread? = null
    private var binding: EglBinding? = null
    private var windowSurface = false
    private var width = 0
    private var height = 0
    private var closed = false

    /** Requested window swap interval (one or zero). It has no effect on a single-buffered pbuffer. */
    var isVsync: Boolean = true
        set(value) {
            check(!closed) { "EGL context is closed" }
            val target = binding
            if (target != null) {
                checkThread()
                if (value != field && windowSurface) {
                    target.whileCurrent { checkEgl(eglSwapInterval(target.display, if (value) EGL_TRUE else EGL_FALSE), "eglSwapInterval") }
                }
            }
            field = value
        }

    /**
     * Create a window surface. This instance does not own or resize the underlying native window.
     *
     * @param nativeWindow Nonzero native window handle, which must outlive the context.
     * @throws IllegalStateException If this instance was already used, or EGL cannot create the context or surface.
     */
    fun create(nativeWindow: Long) {
        require(nativeWindow != 0L) { "Native window handle must not be null" }
        createSurface(EGL_WINDOW_BIT) { display, config, _ ->
            eglCreateWindowSurface(display, config, nativeWindow, null as IntBuffer?)
        }
    }

    /**
     * Create a fixed-size offscreen pbuffer for GLES rendering and readback. No window is opened or presented.
     * The EGL implementation must provide a GLES 3 pbuffer config with RGBA8, 24-bit depth and 8-bit stencil.
     *
     * @param width Positive drawable width in pixels.
     * @param height Positive drawable height in pixels.
     * @throws IllegalArgumentException If a dimension is not positive.
     * @throws IllegalStateException If this instance was already used, or the requested surface is unavailable.
     */
    fun createOffscreen(width: Int, height: Int) {
        require(width > 0 && height > 0) { "Pbuffer dimensions must be positive" }
        createSurface(EGL_PBUFFER_BIT) { display, config, stack ->
            eglCreatePbufferSurface(display, config, stack.ints(EGL_WIDTH, width, EGL_HEIGHT, height, EGL_NONE))
        }
        this.width = width
        this.height = height
    }

    private fun createSurface(type: Int, create: (Long, Long, MemoryStack) -> Long) {
        check(!closed && owner == null) { "EGL context has already been created or closed" }
        owner = Thread.currentThread()
        var previous: EglBinding? = null
        try {
            val display = EglDisplays.acquire()
            lifetime.defer { EglDisplays.release(display) }
            windowSurface = type == EGL_WINDOW_BIT
            withGlesApi {
                val target = allocateBinding(display, type, create)
                val before = EglBinding.current()
                target.bind()
                binding = target
                previous = before
                if (windowSurface && !isVsync) checkEgl(eglSwapInterval(display, EGL_FALSE), "eglSwapInterval")
            }
        } catch (failure: Throwable) {
            val target = binding
            val before = previous
            if (target != null && before != null) {
                runCatching { withGlesApi { before.bind(target.display) } }.onFailure(failure::addSuppressed)
            }
            runCatching { close() }.onFailure(failure::addSuppressed)
            throw failure
        }
    }

    private fun allocateBinding(display: Long, type: Int, create: (Long, Long, MemoryStack) -> Long): EglBinding {
        MemoryStack.stackPush().use { stack ->
            val config = chooseConfig(stack, display, type)
            val context = eglCreateContext(display, config, EGL_NO_CONTEXT, stack.ints(EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE))
            checkEgl(context != EGL_NO_CONTEXT, "eglCreateContext")
            lifetime.defer { checkEgl(eglDestroyContext(display, context), "eglDestroyContext") }

            val surface = create(display, config, stack)
            checkEgl(surface != EGL_NO_SURFACE, if (windowSurface) "eglCreateWindowSurface" else "eglCreatePbufferSurface")
            lifetime.defer { checkEgl(eglDestroySurface(display, surface), "eglDestroySurface") }

            val target = EglBinding(display, surface, surface, context)
            lifetime.defer(target::detachIfCurrent)
            return target
        }
    }

    private fun chooseConfig(stack: MemoryStack, display: Long, type: Int): Long {
        val attributes = stack.ints(
            EGL_RED_SIZE, 8,
            EGL_GREEN_SIZE, 8,
            EGL_BLUE_SIZE, 8,
            EGL_ALPHA_SIZE, 8,
            EGL_DEPTH_SIZE, DEPTH_BITS,
            EGL_STENCIL_SIZE, 8,
            EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
            EGL_SURFACE_TYPE, type,
            EGL_NONE
        )
        val count = stack.mallocInt(1)
        val configs = stack.mallocPointer(1)
        checkEgl(eglChooseConfig(display, attributes, configs, count), "eglChooseConfig")
        check(count[0] != 0) { "No suitable GLES 3 EGL surface config" }
        return configs[0]
    }

    private fun checkThread() {
        check(owner === Thread.currentThread()) { "EGL context belongs to its creating thread" }
    }

    private fun active(): EglBinding {
        val target = checkNotNull(binding) { "EGL context is not active" }
        checkThread()
        return target
    }

    /**
     * Make this context and its draw/read surface current again on the creating thread.
     * Applications using LWJGL GLES must also install the capabilities belonging to this context.
     */
    fun makeCurrent() {
        active().bind()
    }

    /**
     * Notify the current window surface that its native window changed size. ANGLE may require a
     * present when its swapchain still has the old size. A pbuffer has fixed dimensions.
     *
     * @param width Drawable width in pixels (zero when unavailable).
     * @param height Drawable height in pixels (zero when unavailable).
     */
    fun resize(width: Int, height: Int) {
        val target = active()
        require(width >= 0 && height >= 0) { "Drawable dimensions must be nonnegative" }
        if (this.width == width && this.height == height) return
        check(windowSurface) { "An offscreen EGL pbuffer cannot be resized" }

        if (width > 0 && height > 0) {
            MemoryStack.stackPush().use { stack ->
                val w = stack.mallocInt(1)
                val h = stack.mallocInt(1)
                checkEgl(eglQuerySurface(target.display, target.draw, EGL_WIDTH, w), "eglQuerySurface(EGL_WIDTH)")
                checkEgl(eglQuerySurface(target.display, target.draw, EGL_HEIGHT, h), "eglQuerySurface(EGL_HEIGHT)")
                if (width != w[0] || height != h[0]) swapBuffers()
            }
        }
        this.width = width
        this.height = height
    }

    /** Present the window's current draw surface; an offscreen pbuffer has nothing to present. */
    fun swapBuffers() {
        val target = active()
        if (windowSurface) {
            withGlesApi { checkEgl(eglSwapBuffers(target.display, target.draw), "eglSwapBuffers") }
        }
    }

    override fun close() {
        if (closed) return
        if (owner != null) checkThread()
        closed = true
        try {
            lifetime.close()
        } finally {
            binding = null
            owner = null
        }
    }

    private companion object {

        const val DEPTH_BITS = 24
    }
}
