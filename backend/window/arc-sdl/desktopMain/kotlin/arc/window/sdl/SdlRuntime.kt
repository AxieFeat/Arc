package arc.window.sdl

import arc.input.gamepad.Gamepads
import arc.window.WindowBackend
import arc.window.WindowException
import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDLEvents
import org.lwjgl.sdl.SDLInit.SDL_INIT_VIDEO
import org.lwjgl.sdl.SDLInit.SDL_InitSubSystem
import org.lwjgl.sdl.SDLInit.SDL_QuitSubSystem
import org.lwjgl.sdl.SDLVersion.SDL_GetVersion
import org.lwjgl.sdl.SDLVersion.SDL_VERSIONNUM_MAJOR
import org.lwjgl.sdl.SDLVersion.SDL_VERSIONNUM_MICRO
import org.lwjgl.sdl.SDLVersion.SDL_VERSIONNUM_MINOR
import org.lwjgl.sdl.SDL_Event
import org.lwjgl.system.MemoryStack

internal fun checkSdl(success: Boolean, operation: String) {
    if (!success) throw WindowException("$operation failed: ${SDL_GetError()}")
}

/**
 * SDL has a single event queue for all windows on the video thread.
 */
internal object SdlRuntime : WindowBackend, Gamepads.Source {

    private val windows = mutableMapOf<Int, SdlWindow>()
    private var owner: Thread? = null
    private var users = 0
    var gamepadRevision = 0L
        private set

    override val name get() = SDL.id

    override val version by lazy {
        val value = SDL_GetVersion()
        "${SDL_VERSIONNUM_MAJOR(value)}.${SDL_VERSIONNUM_MINOR(value)}.${SDL_VERSIONNUM_MICRO(value)}"
    }

    override fun openGamepads(): Gamepads.Session = SdlGamepads.open()

    fun acquire() {
        if (users == 0) {
            checkSdl(SDL_InitSubSystem(SDL_INIT_VIDEO), "SDL_InitSubSystem")
            owner = Thread.currentThread()
        }
        checkThread()
        users++
    }

    fun checkThread() {
        check(owner === Thread.currentThread()) { "SDL video belongs to the window thread" }
    }

    fun release() {
        checkThread()
        if (--users == 0) {
            SDL_QuitSubSystem(SDL_INIT_VIDEO)
            owner = null
        }
    }

    fun attach(id: Int, window: SdlWindow) {
        check(id !in windows)
        windows[id] = window
    }

    fun detach(id: Int) {
        windows.remove(id)
    }

    fun poll(timeoutMillis: Int = 0) {
        checkThread()
        MemoryStack.stackPush().use { stack ->
            val event = SDL_Event.malloc(stack)
            if (timeoutMillis > 0 && SDLEvents.SDL_WaitEventTimeout(event, timeoutMillis)) dispatch(event)
            while (users > 0 && SDLEvents.SDL_PollEvent(event)) {
                dispatch(event)
            }
        }
    }

    private fun dispatch(event: SDL_Event) {
        if (event.type() == SDLEvents.SDL_EVENT_QUIT) {
            windows.values.forEach { it.requestClose() }
            return
        }

        val type = event.type()
        if (type == SDLEvents.SDL_EVENT_GAMEPAD_ADDED || type == SDLEvents.SDL_EVENT_GAMEPAD_REMOVED ||
            type == SDLEvents.SDL_EVENT_GAMEPAD_REMAPPED
        ) {
            gamepadRevision++
            return
        }

        // Copy the payload into the owning window's queue before SDL reuses the event.
        val id = when (event.type()) {
            in SDLEvents.SDL_EVENT_WINDOW_FIRST..SDLEvents.SDL_EVENT_WINDOW_LAST -> event.window().windowID()
            SDLEvents.SDL_EVENT_KEY_DOWN, SDLEvents.SDL_EVENT_KEY_UP -> event.key().windowID()
            SDLEvents.SDL_EVENT_TEXT_INPUT -> event.text().windowID()
            SDLEvents.SDL_EVENT_MOUSE_MOTION -> event.motion().windowID()
            SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN, SDLEvents.SDL_EVENT_MOUSE_BUTTON_UP -> event.button().windowID()
            SDLEvents.SDL_EVENT_MOUSE_WHEEL -> event.wheel().windowID()
            else -> return
        }

        windows[id]?.receive(event)
    }
}
