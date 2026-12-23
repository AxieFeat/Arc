package arc.window.glfw

import arc.DriverLifetime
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

private const val WINDOW_NOT_INITIALIZED = "Window is not initialized"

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
    private val lifetime = DriverLifetime()

    override var clipboardText: String
        get() {
            return GLFW.glfwGetClipboardString(handle) ?: ""
        }
        set(value) {
            require(handle != MemoryUtil.NULL) { WINDOW_NOT_INITIALIZED }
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
                val previous = GLFW.glfwGetCurrentContext()
                if (previous != handle) GLFW.glfwMakeContextCurrent(handle)
                try {
                    GLFW.glfwSwapInterval(if (value) GLFW.GLFW_TRUE else GLFW.GLFW_FALSE)
                } finally {
                    if (previous != handle) GLFW.glfwMakeContextCurrent(previous)
                }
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

    /**
     * Release any context-owned resources after notifying window owners and before destroying the native window.
     * Also runs if [attachContext] only partially completed.
     */
    protected open fun detachContext() {}

    override fun setCursor(shape: CursorShape) {
        require(handle != MemoryUtil.NULL && !closed)
        cursors.set(handle, shape)
    }

    override fun create() {
        check(!closed && !initialized) { "GLFW window has already been created or closed" }
        try {
            GlfwRuntime.acquire()
            lifetime.defer(GlfwRuntime::release)
            initialized = true

            GLFW.glfwDefaultWindowHints()
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, if (isHidden) GLFW.GLFW_FALSE else GLFW.GLFW_TRUE)
            GLFW.glfwWindowHint(GLFW.GLFW_RESIZABLE, if (isResizable) GLFW.GLFW_TRUE else GLFW.GLFW_FALSE)
            configureWindow()

            val window = GLFW.glfwCreateWindow(width, height, name, MemoryUtil.NULL, MemoryUtil.NULL)
            if (window == MemoryUtil.NULL) throw WindowException("Unable to create GLFW window")
            handle = window
            lifetime.defer {
                try {
                    GLFW.glfwDestroyWindow(window)
                } finally {
                    handle = MemoryUtil.NULL
                }
            }
            lifetime.defer { Callbacks.glfwFreeCallbacks(window) }
            lifetime.defer(cursors::close)
            if (!isShowCursor) GLFW.glfwSetInputMode(handle, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED)
            lifetime.defer(::detachContext)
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
        if (initialized) GlfwRuntime.checkThread()
        closed = true

        lifetime.defer(events::close)
        lifetime.close()
        logger.info { "GLFW window has been closed" }
    }

    internal fun notifyHandler(callback: WindowHandler.() -> Unit) {
        // GLFW forbids destroying windows (or terminating GLFW) from native callbacks.
        GlfwRuntime.deferHandler { if (!closed) handler.callback() }
    }

    override fun pollEvents() {
        check(!closed && handle != MemoryUtil.NULL) { WINDOW_NOT_INITIALIZED }
        GLFW.glfwPollEvents()
        GlfwRuntime.deliverHandlers()
        if (!closed) events.drainAutomatically()
    }

    override fun isPhysicallyPressed(key: KeyCode): Boolean = !closed && handle != MemoryUtil.NULL && glfwKeyPressed(handle, key)

    override fun waitEvents(timeout: Double) {
        check(!closed && handle != MemoryUtil.NULL) { WINDOW_NOT_INITIALIZED }
        require(timeout.isFinite() && timeout > 0)
        GLFW.glfwWaitEventsTimeout(timeout)
        GlfwRuntime.deliverHandlers()
        if (!closed) events.drainAutomatically()
    }

    override fun shouldClose(): Boolean = closed || (handle != MemoryUtil.NULL && GLFW.glfwWindowShouldClose(handle))

    override fun resize(width: Int, height: Int) {
        check(!closed && handle != MemoryUtil.NULL) { WINDOW_NOT_INITIALIZED }
        require(width > 0 && height > 0) { "Window dimensions must be positive" }
        GLFW.glfwSetWindowSize(handle, width, height)
        GlfwRuntime.deliverHandlers()
    }
}
