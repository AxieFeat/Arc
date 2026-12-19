package arc.window.glfw

import arc.input.KeyCode
import arc.window.CursorShape
import arc.window.Window
import arc.window.WindowBackend
import arc.window.WindowEvents
import arc.window.WindowException
import arc.window.WindowHandler
import arc.window.WindowMetrics
import arc.window.forwardPointerEvents
import arc.window.resetPointer
import io.github.oshai.kotlinlogging.KLogger
import korlibs.math.geom.Vector2I
import org.lwjgl.glfw.Callbacks
import org.lwjgl.glfw.GLFW
import org.lwjgl.system.MemoryUtil

abstract class AbstractGlfwWindow(
    name: String,
    override var handler: WindowHandler,
    override var width: Int,
    override var height: Int,
    override val isResizable: Boolean
) : Window {

    protected abstract val logger: KLogger

    override val backend: WindowBackend
        get() = GlfwWindowBackend

    @Suppress("OVERRIDE_DEPRECATION") // Expose the legacy window handle for existing clients.
    override var handle: Long = 0
    override var position: Vector2I = Vector2I(0, 0)
    override var isFocus: Boolean = true
    override val events = WindowEvents()

    init {
        forwardPointerEvents()
    }

    final override var metrics = WindowMetrics(width, height, width, height)
        internal set
    private var initialized = false
    private var closed = false
    private val cursors = GlfwCursors()

    override var clipboardText: String
        get() {
            return GLFW.glfwGetClipboardString(handle) ?: ""
        }
        set(value) {
            require(handle != MemoryUtil.NULL) { "Window is not initialized" }
            GLFW.glfwSetClipboardString(handle, value)
        }

    override var name: String = name
        set(value) {
            field = value

            if (handle != MemoryUtil.NULL) GLFW.glfwSetWindowTitle(handle, value)
        }

    override val timeFromInitialize: Double
        get() = GLFW.glfwGetTime()

    override var isHidden: Boolean = false
        set(value) {
            if (handle != MemoryUtil.NULL && value != field) {
                if (value) GLFW.glfwHideWindow(handle) else GLFW.glfwShowWindow(handle)
            }

            field = value
        }

    override var isVsync: Boolean = true
        set(value) {
            if (handle != MemoryUtil.NULL && value != field) {
                GLFW.glfwSwapInterval(if (value) GLFW.GLFW_TRUE else GLFW.GLFW_FALSE)
            }

            field = value
        }

    override var isShowCursor: Boolean = true
        set(value) {
            if (handle != MemoryUtil.NULL && value != field) {
                events.resetPointer()
                GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, if (value) GLFW.GLFW_CURSOR_NORMAL else GLFW.GLFW_CURSOR_DISABLED)
            }

            field = value
        }

    /**
     * Set driver-specific hints before the native window is created.
     */
    protected open fun configureWindow() {}

    /**
     * Make the graphics context current if required by the presentation adapter.
     */
    protected open fun attachContext() {}

    override fun setCursor(shape: CursorShape) {
        require(handle != MemoryUtil.NULL && !closed)
        cursors.set(handle, shape)
    }

    override fun create() {
        check(!closed && !initialized) { "GLFW window has already been created or closed" }
        try {
            GlfwRuntime.acquire()
            initialized = true

            GLFW.glfwDefaultWindowHints()
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, if (isHidden) GLFW.GLFW_FALSE else GLFW.GLFW_TRUE)
            GLFW.glfwWindowHint(GLFW.GLFW_RESIZABLE, if (isResizable) GLFW.GLFW_TRUE else GLFW.GLFW_FALSE)
            configureWindow()

            handle = GLFW.glfwCreateWindow(width, height, name, MemoryUtil.NULL, MemoryUtil.NULL)
            if (handle == MemoryUtil.NULL) throw WindowException("Unable to create GLFW window")
            if (!isShowCursor) GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED)
            attachContext()
            GlfwCallbacks(this, handle).register()

            logger.atInfo {
                message = "Initialized GLFW window"
                payload = mapOf(
                    "name" to name,
                    "width" to width,
                    "height" to height,
                    "resizable" to isResizable,
                    "isVsync" to isVsync
                )
            }
        } catch (failure: Throwable) {
            runCatching { close() }.onFailure(failure::addSuppressed)
            throw failure
        }
    }

    override fun close() {
        if (closed) return
        closed = true

        val result = runCatching { events.close() }
        if (!initialized) return result.getOrThrow()

        try {
            cursors.close()
            logger.info { "Closing GLFW window" }

            if (handle != MemoryUtil.NULL) {
                Callbacks.glfwFreeCallbacks(handle)
                GLFW.glfwDestroyWindow(handle)
                logger.debug { "Destroyed GLFW window $handle" }
                handle = MemoryUtil.NULL
            }
        } finally {
            initialized = false
            GlfwRuntime.release()
        }

        logger.info { "GLFW window has been closed" }
        result.getOrThrow()
    }

    override fun pollEvents() {
        GLFW.glfwPollEvents()
        events.drainAutomatically()
    }

    override fun isPhysicallyPressed(key: KeyCode): Boolean = !closed && glfwKeyPressed(handle, key)

    override fun waitEvents(timeout: Double) {
        require(timeout.isFinite() && timeout > 0)
        GLFW.glfwWaitEventsTimeout(timeout)
        events.drainAutomatically()
    }

    override fun shouldClose(): Boolean {
        return GLFW.glfwWindowShouldClose(handle)
    }

    override fun resize(width: Int, height: Int) {
        GLFW.glfwSetWindowSize(handle, width, height)
    }

}
