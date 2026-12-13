package arc.samples

import arc.Application
import arc.ArcObjectProvider
import arc.ArcRuntime
import arc.gl.OpenGL
import arc.graphics.GraphicsDriver
import arc.input.CameraControls
import arc.input.KeyCode
import arc.input.SdlInputExtension
import arc.input.WindowInputEngine
import arc.window.CursorShape
import arc.window.KeyAction
import arc.window.KeyboardEvent
import arc.window.OpenGLSurfaceRequest
import arc.window.PointerWheel
import arc.window.SurfaceRequest
import arc.window.UnicodeCommit
import arc.window.Window
import arc.window.WindowDriver
import arc.window.WindowException
import arc.window.WindowHandler
import arc.window.sdl.SDL
import org.lwjgl.sdl.SDLEvents
import org.lwjgl.sdl.SDLInit
import org.lwjgl.sdl.SDLKeyboard
import org.lwjgl.sdl.SDLMouse
import org.lwjgl.sdl.SDLStdinc.SDL_free
import org.lwjgl.sdl.SDLVideo
import org.lwjgl.system.MemoryStack

/**
 * Runs in a separate JVM with the SDL desktop runtime and the native OpenGL driver.
 */
fun main() {
    val loader = WindowDriver::class.java.classLoader
    check(loader.getResource("arc/window/glfw/GLFW.class") == null)
    check(loader.getResource("org/lwjgl/glfw/GLFW.class") == null)

    checkContextRollback()
    val application = createApplication {
        val unsupported = object : GraphicsDriver by OpenGL {
            override val id = "unavailable"
            override val surface = object : SurfaceRequest {}
        }
        val failure = runCatching {
            ArcRuntime.configure {
                window(SDL)
                graphics(unsupported)
            }
        }.exceptionOrNull()
        check(failure is IllegalArgumentException && failure.message.orEmpty().contains("No compatible surface"))

        ArcRuntime.configure {
            window(SDL)
            graphics(OpenGL)
        }
    }

    SdlInputExtension.bootstrap(ArcObjectProvider).use { input ->
        repeat(2) {
            application.init()
            val window = application.window
            try {
                window.isHidden = true
                window.pollEvents()
                input.hook(window)
                application.checkWindow(input)
            } finally {
                application.close()
            }
            check(window.events.listenerCount == 0)
            check(SDLInit.SDL_WasInit(SDLInit.SDL_INIT_VIDEO) == 0)
        }
    }
    println("S06 SDL3 rollback, window services, native camera input and restart PASSED")
}

@Suppress("MagicNumber")
private fun checkContextRollback() {
    // Retain a video reference to inspect SDL's live windows after a failed GL request.
    check(SDLInit.SDL_InitSubSystem(SDLInit.SDL_INIT_VIDEO))
    try {
        val factory = checkNotNull(SDL.factory(OpenGLSurfaceRequest(99, 0)))
        val window = factory.create("Invalid GL request", object : WindowHandler {}, 320, 240, false)
        window.isHidden = true
        val error = runCatching { window.create() }.exceptionOrNull()
        check(error is WindowException) { "Expected a rejected context request, got $error" }
        check(window.shouldClose() && window.events.listenerCount == 0)
        val windows = checkNotNull(SDLVideo.SDL_GetWindows())
        try {
            check(windows.remaining() == 0) { "Failed GL initialization left a window alive" }
        } finally {
            SDL_free(windows)
        }
        check(SDLVideo.SDL_GL_GetCurrentContext() == 0L)
        window.close()
        println("S06 rejected context released: ${error.message}")
    } finally {
        SDLInit.SDL_QuitSubSystem(SDLInit.SDL_INIT_VIDEO)
    }
}

@Suppress("DEPRECATION", "MagicNumber")
private fun Application.checkWindow(input: WindowInputEngine) {
    val handle = window.handle
    val id = SDLVideo.SDL_GetWindowID(handle)
    check(id != 0 && SDLVideo.SDL_GL_GetCurrentWindow() == handle)
    check(SDLKeyboard.SDL_TextInputActive(handle))

    window.name = "Arc S06 — SDL"
    check(SDLVideo.SDL_GetWindowTitle(handle) == window.name)
    for (shape in CursorShape.entries) window.setCursor(shape)
    check(window.timeFromInitialize >= 0.0)

    val events = SdlEvents(id)
    events.focus(true)
    window.pollEvents()
    window.checkTextAndButtons(input, events)
    window.checkCamera(input, events)
    window.checkResize(handle)

    window.checkSwapInterval()
    events.window(SDLEvents.SDL_EVENT_WINDOW_MINIMIZED)
    renderContext.beginFrame()
    try {
        check(window.metrics.minimized && !window.metrics.drawable)
    } finally {
        renderContext.endFrame()
    }
    events.window(SDLEvents.SDL_EVENT_WINDOW_RESTORED)
    window.waitEvents()
    check(window.metrics.drawable)

    renderContext.beginFrame()
    renderContext.endFrame()
    events.window(SDLEvents.SDL_EVENT_WINDOW_CLOSE_REQUESTED)
    window.pollEvents()
    check(window.shouldClose())
}

private fun Window.checkSwapInterval() {
    val initial = isVsync
    MemoryStack.stackPush().use { stack ->
        val interval = stack.mallocInt(1)
        for (enabled in listOf(!initial, initial)) {
            isVsync = enabled
            check(SDLVideo.SDL_GL_GetSwapInterval(interval))
            check((interval[0] != 0) == enabled)
        }
    }
}

@Suppress("MagicNumber")
private fun Window.checkResize(handle: Long) {
    val generation = metrics.generation
    resize(432, 256)
    check(SDLVideo.SDL_SyncWindow(handle))
    pollEvents()

    MemoryStack.stackPush().use { stack ->
        val w = stack.mallocInt(1)
        val h = stack.mallocInt(1)
        check(SDLVideo.SDL_GetWindowSizeInPixels(handle, w, h))
        check(width == w[0] && height == h[0])
        check(metrics.logicalWidth == 432 && metrics.logicalHeight == 256)
        check(metrics.framebufferWidth == width && metrics.framebufferHeight == height)
        check(metrics.generation > generation && metrics.scaleX > 0f && metrics.scaleY > 0f)
    }
}

private fun Window.checkTextAndButtons(input: WindowInputEngine, source: SdlEvents) {
    val text = "Ж🌐"
    var commit: String? = null
    var key: KeyboardEvent? = null
    var scroll: PointerWheel? = null
    events.subscribe {
        when (it) {
            is UnicodeCommit -> commit = it.text
            is KeyboardEvent -> key = it
            is PointerWheel -> scroll = it
        }
        false
    }.use {
        events.deferAutomaticDelivery().use {
            source.key(KeyCode.KEY_W, KeyAction.PRESS)
            source.button(true)
            source.wheel()
            source.text(text, ::pollEvents)
            check(commit == null && key == null && scroll == null)
            events.drain()
        }

        check(commit == text && key?.keyName == "ц" && key.modifiers.shift)
        check(scroll?.deltaX == -1.0 && scroll.deltaY == -2.0)
        check(input.keyboard.isPressed(KeyCode.KEY_W) && input.mouse.isPressed(KeyCode.MOUSE_RIGHT))
        source.button(false)
        source.key(KeyCode.KEY_W, KeyAction.RELEASE)
        pollEvents()
        check(!input.keyboard.isPressed(KeyCode.KEY_W) && !input.mouse.isPressed(KeyCode.MOUSE_RIGHT))
    }
}

@Suppress("DEPRECATION")
private fun Window.checkCamera(input: WindowInputEngine, source: SdlEvents) {
    val reference = CameraScene(width, height)
    val expected = CameraScenario.record(reference)
    val scene = CameraScene(width, height)
    val captures = mutableListOf<Boolean>()

    CameraControls(input) { captured ->
        isShowCursor = !captured
        check(SDLMouse.SDL_GetWindowRelativeMouseMode(handle) == captured)
        captures.add(captured)
    }.use { controls ->
        val frames = CameraScenario(scene, source::post, ::pollEvents).record(controls)
        check(frames == expected) { "Native SDL actions differ from S05: $frames" }
        check(captures == listOf(true, false, true))
        check(scene.camera.position == reference.camera.position)
        check(scene.camera.ray.direction == reference.camera.ray.direction)
    }
    isShowCursor = true
}
