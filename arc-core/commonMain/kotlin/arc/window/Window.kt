package arc.window

import arc.Arc.single
import arc.annotations.TypeFactory
import arc.annotations.InternalApi
import arc.input.KeyCode
import korlibs.math.geom.Vector2I
import kotlin.jvm.JvmStatic

/**
 * This interface represents a window of the application.
 */
interface Window {

    /**
     * Logical cursor/window units and framebuffer pixels are deliberately separate.
     */
    val metrics: WindowMetrics
        get() = WindowMetrics(width, height, width, height, focused = isFocus)

    /**
     * Ordered input transport owned by this window.
     */
    val events: WindowEvents
        get() = throw UnsupportedOperationException("This window does not provide ordered events")

    /**
     * Driver-specific identifier for legacy integrations, valid only while the window is open.
     */
    @Deprecated("Use Window.events for input and a typed window adapter for native presentation")
    val handle: Long

    /**
     * Represents the handler for window events.
     */
    var handler: WindowHandler

    /**
     * Info about a backend library of window implementation.
     */
    val backend: WindowBackend

    /**
     * Represents the current text stored in the clipboard of current window.
     */
    var clipboardText: String

    /**
     * The name of the window.
     */
    var name: String

    /**
     * Represents the current width of the window.
     */
    val width: Int

    /**
     * Represents the height of the window in pixels.
     */
    val height: Int

    /**
     * Represents the position of the window in a 2D coordinate space.
     */
    val position: Vector2I

    /**
     * Get elapsed time since a window is initialized.
     */
    val timeFromInitialize: Double

    /**
     * Indicates whether the window currently has input focus.
     */
    val isFocus: Boolean

    /**
     * Is window can be resized.
     */
    val isResizable: Boolean

    /**
     * Indicates whether the window is currently hidden.
     */
    var isHidden: Boolean

    /**
     * Indicates whether the window has Vsync.
     */
    var isVsync: Boolean

    /**
     * Is the cursor viewable in this window?
     */
    var isShowCursor: Boolean

    /**
     * Queries a physical key or button independently of UI masking.
     * Hosts without a physical polling API report false.
     *
     * @param key Physical key to query.
     *
     * @return True if the physical key is currently down.
     */
    fun isPhysicallyPressed(key: KeyCode): Boolean = false

    /**
     * Resizes the window to the specified width and height.
     *
     * @param width The new width of the window.
     * @param height The new height of the window.
     */
    fun resize(width: Int, height: Int)

    /**
     * Selects a standard cursor shape for the current window.
     *
     * @param shape System cursor to display.
     */
    fun setCursor(shape: CursorShape) {
        throw UnsupportedOperationException("Cursor shapes are not supported by this window")
    }

    /**
     * Initialize window.
     */
    fun create()

    /**
     * Processes pending events when rendering is suspended. Event-driven hosts receive them directly.
     */
    fun pollEvents() {}

    /**
     * Wait for input for at most [timeout] seconds while the drawable is unavailable.
     * Event-driven hosts retain control of their own scheduler.
     *
     * @param timeout Maximum time to wait for an event.
     */
    fun waitEvents(timeout: Double = IDLE_TIMEOUT) = pollEvents()

    /**
     * Closes the window and releases any associated resources.
     */
    fun close()

    /**
     * Is window should close.
     *
     * @return True if the window has received a close request.
     */
    fun shouldClose(): Boolean

    @InternalApi
    @TypeFactory
    interface Factory {

        fun create(
            name: String,
            handler: WindowHandler,
            width: Int,
            height: Int,
            isResizable: Boolean,
        ): Window
    }

    companion object {

        private const val IDLE_TIMEOUT = 0.05

        /**
         * Creates an adapter using the window factory negotiated for this application.
         * The caller owns the returned window and calls [Window.create] before using it.
         *
         * @param name Name of a window.
         * @param handler Event handler of a window.
         * @param width Width of a window.
         * @param height Height of a window.
         * @param isResizable Is window can be resized.
         *
         * @return New instance of [Window].
         */
        @JvmStatic
        fun of(
            name: String,
            handler: WindowHandler,
            width: Int,
            height: Int,
            isResizable: Boolean = true,
        ): Window {
            return single<Factory>().create(name, handler, width, height, isResizable)
        }
    }
}
