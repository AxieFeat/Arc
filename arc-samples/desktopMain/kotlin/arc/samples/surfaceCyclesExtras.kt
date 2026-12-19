package arc.samples

import arc.Application
import arc.input.KeyCode
import arc.input.WindowInputEngine
import arc.window.KeyAction
import org.lwjgl.sdl.SDLEvents
import org.lwjgl.sdl.SDLVideo
import java.io.File
import java.util.Properties

private const val CYCLES = 20

@Suppress("DEPRECATION", "MagicNumber") // Exercise the legacy window API alongside the current input path.
internal fun Application.runSurfaceCycles(frame: ControlFrame, directory: File, report: Properties) {
    check(window.backend.name == "sdl")
    val events = SdlEvents(SDLVideo.SDL_GetWindowID(window.handle))
    val es = backend.name == "opengles"
    window.pollEvents()

    WindowInputEngine().use { input ->
        input.hook(window)
        frame.withScene(renderContext, es = es) { draw ->
            repeat(CYCLES) { cycle ->
                window.resize(448 + cycle * 2, 320 + cycle * 2)
                check(SDLVideo.SDL_SyncWindow(window.handle))
                window.isVsync = cycle % 2 == 0
                check(window.isVsync == (cycle % 2 == 0))
                events.window(SDLEvents.SDL_EVENT_WINDOW_MINIMIZED)
                window.pollEvents()
                check(!window.metrics.drawable && window.metrics.minimized)

                events.window(SDLEvents.SDL_EVENT_WINDOW_RESTORED)
                events.focus(true)
                events.key(KeyCode.KEY_W, KeyAction.PRESS)
                window.waitEvents()
                check(window.metrics.drawable && window.metrics.logicalWidth == 448 + cycle * 2)
                renderContext.beginFrame()
                try {
                    check(input.keyboard.isPressed(KeyCode.KEY_W))
                    draw()
                    if (es) frame.capture(this, directory, "frame-$cycle.png", report)
                } finally {
                    renderContext.endFrame()
                }

                if (!es) frame.capture(this, directory, "frame-$cycle.png", report)
                events.key(KeyCode.KEY_W, KeyAction.RELEASE)
                window.pollEvents()
                check(input.keyboard.isReleased(KeyCode.KEY_W))
            }
        }
    }

    report["surfaceCycles"] = CYCLES.toString()
}
