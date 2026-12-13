package arc.window.sdl

import arc.window.FocusEvent
import arc.window.MetricsEvent
import arc.window.WindowMetrics
import korlibs.math.geom.Vector2I
import org.lwjgl.sdl.SDLEvents
import org.lwjgl.sdl.SDLTimer.SDL_GetTicksNS
import org.lwjgl.sdl.SDLVideo
import org.lwjgl.sdl.SDL_WindowEvent
import org.lwjgl.system.MemoryStack

internal class SdlGeometry(width: Int, height: Int) {

    var position = Vector2I(0, 0)
        private set

    var metrics = WindowMetrics(width, height, width, height)
        private set

    fun initialize(window: SdlWindow) {
        MemoryStack.stackPush().use { stack ->
            val x = stack.callocInt(1)
            val y = stack.callocInt(1)
            if (SDLVideo.SDL_GetWindowPosition(window.handle, x, y)) position = Vector2I(x[0], y[0])
        }

        val flags = SDLVideo.SDL_GetWindowFlags(window.handle)
        val time = SDL_GetTicksNS()
        val focus = flags and SDLVideo.SDL_WINDOW_INPUT_FOCUS != 0L
        refresh(window, time, focus, flags and SDLVideo.SDL_WINDOW_MINIMIZED != 0L)
        window.events.enqueue(FocusEvent(focus, window.events.nextSequence(), time, window.id.toLong()))
    }

    fun update(window: SdlWindow, event: SDL_WindowEvent) {
        val time = event.timestamp()
        when (event.type()) {
            SDLEvents.SDL_EVENT_WINDOW_MOVED -> {
                position = Vector2I(event.data1(), event.data2())
                window.handler.windowMove(position.x, position.y)
            }

            SDLEvents.SDL_EVENT_WINDOW_FOCUS_GAINED, SDLEvents.SDL_EVENT_WINDOW_FOCUS_LOST -> {
                val focus = event.type() == SDLEvents.SDL_EVENT_WINDOW_FOCUS_GAINED
                publish(window, metrics.copy(focused = focus), time)
                window.events.enqueue(FocusEvent(focus, window.events.nextSequence(), time, window.id.toLong()))
                window.handler.focus(focus)
            }

            SDLEvents.SDL_EVENT_WINDOW_MINIMIZED -> {
                publish(window, metrics.copy(minimized = true), time)
            }
            SDLEvents.SDL_EVENT_WINDOW_MAXIMIZED, SDLEvents.SDL_EVENT_WINDOW_RESTORED -> {
                refresh(window, time, minimized = false)
            }

            SDLEvents.SDL_EVENT_WINDOW_PIXEL_SIZE_CHANGED,
            SDLEvents.SDL_EVENT_WINDOW_RESIZED,
            SDLEvents.SDL_EVENT_WINDOW_DISPLAY_CHANGED,
            SDLEvents.SDL_EVENT_WINDOW_DISPLAY_SCALE_CHANGED -> {
                refresh(window, time)
            }
        }
    }

    private fun refresh(window: SdlWindow, time: Long, focus: Boolean = metrics.focused, minimized: Boolean = metrics.minimized) {
        MemoryStack.stackPush().use { stack ->
            val w = stack.mallocInt(1)
            val h = stack.mallocInt(1)
            checkSdl(SDLVideo.SDL_GetWindowSize(window.handle, w, h), "SDL_GetWindowSize")
            val logicalWidth = w[0]
            val logicalHeight = h[0]

            checkSdl(SDLVideo.SDL_GetWindowSizeInPixels(window.handle, w, h), "SDL_GetWindowSizeInPixels")
            val scale = SDLVideo.SDL_GetWindowDisplayScale(window.handle).takeIf { it > 0f } ?: 1f
            val next = WindowMetrics(logicalWidth, logicalHeight, w[0], h[0], scale, scale, focus, minimized, metrics.generation)
            publish(window, next, time)
        }
    }

    private fun publish(window: SdlWindow, next: WindowMetrics, time: Long) {
        val previous = metrics
        if (previous == next && previous.generation != 0L) return

        metrics = next.copy(generation = previous.generation + 1)
        window.events.enqueue(MetricsEvent(metrics, window.events.nextSequence(), time, window.id.toLong()))
        if (previous.framebufferWidth != window.width || previous.framebufferHeight != window.height) {
            window.handler.resize(window.width, window.height)
        }
    }
}
