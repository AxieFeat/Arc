package arc.window.sdl

import arc.DriverLifetime
import arc.input.KeyCode
import arc.window.CursorShape
import arc.window.Window
import arc.window.WindowEvents
import arc.window.WindowHandler
import arc.window.forwardPointerEvents
import arc.window.resetPointer
import korlibs.math.geom.Vector2I
import org.lwjgl.sdl.SDLClipboard
import org.lwjgl.sdl.SDLEvents
import org.lwjgl.sdl.SDLKeyboard
import org.lwjgl.sdl.SDLMouse
import org.lwjgl.sdl.SDLTimer.SDL_GetTicksNS
import org.lwjgl.sdl.SDLVideo
import org.lwjgl.sdl.SDL_Event
import org.lwjgl.system.MemoryUtil.NULL

internal abstract class SdlWindow(
    name: String,
    override var handler: WindowHandler,
    width: Int,
    height: Int,
    override val isResizable: Boolean
) : Window {

    private val lifetime = DriverLifetime()
    private val geometry = SdlGeometry(width, height)
    private val cursors = SdlCursors()
    private val input = SdlInput(this)
    private var started = 0L
    private var hidden = false
    private var closing = false
    private var closed = false

    @Suppress("OVERRIDE_DEPRECATION") // Expose the legacy window handle for existing clients.
    final override var handle = NULL
        private set

    var id = 0
        private set

    override val events = WindowEvents()
    override val backend get() = SdlRuntime
    override val metrics get() = geometry.metrics
    override val width get() = metrics.framebufferWidth
    override val height get() = metrics.framebufferHeight
    override val isFocus get() = metrics.focused
    override val position: Vector2I get() = geometry.position
    override val timeFromInitialize get() = if (handle == NULL) 0.0 else (SDL_GetTicksNS() - started) / NANOS_PER_SECOND

    override var name = name
        set(value) {
            if (handle != NULL) checkSdl(SDLVideo.SDL_SetWindowTitle(handle, value), "SDL_SetWindowTitle")
            field = value
        }

    override var isHidden: Boolean
        get() = hidden
        set(value) {
            if (handle != NULL && value != hidden) {
                val changed = if (value) SDLVideo.SDL_HideWindow(handle) else SDLVideo.SDL_ShowWindow(handle)
                checkSdl(changed, "Change SDL window visibility")
            }
            hidden = value
        }

    override var isShowCursor = true
        set(value) {
            if (handle != NULL && value != field) {
                checkSdl(SDLMouse.SDL_SetWindowRelativeMouseMode(handle, !value), "SDL_SetWindowRelativeMouseMode")
                events.resetPointer()
            }
            field = value
        }

    override var clipboardText: String
        get() {
            SdlRuntime.checkThread()
            return SDLClipboard.SDL_GetClipboardText().orEmpty()
        }
        set(value) {
            SdlRuntime.checkThread()
            checkSdl(SDLClipboard.SDL_SetClipboardText(value), "SDL_SetClipboardText")
        }

    init {
        forwardPointerEvents()
    }

    protected abstract fun configureWindow(): Long

    protected abstract fun attachContext(lifetime: DriverLifetime)

    override fun create() {
        check(!closed && handle == NULL) { "SDL window has already been created or closed" }
        try {
            SdlRuntime.acquire()
            lifetime.defer(SdlRuntime::release)
            started = SDL_GetTicksNS()

            var flags = configureWindow() or SDLVideo.SDL_WINDOW_HIGH_PIXEL_DENSITY
            if (isResizable) flags = flags or SDLVideo.SDL_WINDOW_RESIZABLE
            if (isHidden) flags = flags or SDLVideo.SDL_WINDOW_HIDDEN

            handle = SDLVideo.SDL_CreateWindow(name, metrics.logicalWidth, metrics.logicalHeight, flags)
            checkSdl(handle != NULL, "SDL_CreateWindow")
            lifetime.defer {
                SDLVideo.SDL_DestroyWindow(handle)
                handle = NULL
            }

            id = SDLVideo.SDL_GetWindowID(handle)
            checkSdl(id != 0, "SDL_GetWindowID")
            attachContext(lifetime)
            lifetime.defer(cursors::close)
            if (!isShowCursor) {
                checkSdl(SDLMouse.SDL_SetWindowRelativeMouseMode(handle, true), "SDL_SetWindowRelativeMouseMode")
            }

            checkSdl(SDLKeyboard.SDL_StartTextInput(handle), "SDL_StartTextInput")
            lifetime.defer { SDLKeyboard.SDL_StopTextInput(handle) }
            SdlRuntime.attach(id, this)
            lifetime.defer { SdlRuntime.detach(id) }
            geometry.initialize(this)
        } catch (failure: Throwable) {
            runCatching { close() }.onFailure(failure::addSuppressed)
            throw failure
        }
    }

    override fun resize(width: Int, height: Int) {
        checkSdl(SDLVideo.SDL_SetWindowSize(handle, width, height), "SDL_SetWindowSize")
    }

    override fun setCursor(shape: CursorShape) = cursors.select(shape)

    override fun isPhysicallyPressed(key: KeyCode) = handle != NULL && input.isPressed(key)

    override fun pollEvents() {
        check(!closed && handle != NULL)
        SdlRuntime.poll()
        if (!closed) events.drainAutomatically()
    }

    override fun waitEvents(timeout: Double) {
        check(!closed && handle != NULL)
        require(timeout.isFinite() && timeout > 0)
        SdlRuntime.poll((timeout * MILLIS_PER_SECOND).toInt().coerceAtLeast(1))
        if (!closed) events.drainAutomatically()
    }

    fun receive(event: SDL_Event) {
        if (closed) return
        if (event.type() == SDLEvents.SDL_EVENT_WINDOW_MOUSE_ENTER) cursors.restore()

        when (event.type()) {
            SDLEvents.SDL_EVENT_WINDOW_SHOWN -> hidden = false
            SDLEvents.SDL_EVENT_WINDOW_HIDDEN -> hidden = true
            SDLEvents.SDL_EVENT_WINDOW_CLOSE_REQUESTED -> requestClose()
            SDLEvents.SDL_EVENT_WINDOW_MOUSE_ENTER, SDLEvents.SDL_EVENT_WINDOW_MOUSE_LEAVE -> input.receive(event)
            in SDLEvents.SDL_EVENT_WINDOW_FIRST..SDLEvents.SDL_EVENT_WINDOW_LAST -> geometry.update(this, event.window())
            else -> input.receive(event)
        }
    }

    fun requestClose() {
        closing = true
    }

    override fun shouldClose() = closing || closed

    override fun close() {
        if (closed) return
        if (handle != NULL) SdlRuntime.checkThread()
        closed = true
        lifetime.defer(events::close)
        lifetime.close()
    }

    companion object {

        private const val NANOS_PER_SECOND = 1_000_000_000.0
        private const val MILLIS_PER_SECOND = 1_000.0
    }
}
