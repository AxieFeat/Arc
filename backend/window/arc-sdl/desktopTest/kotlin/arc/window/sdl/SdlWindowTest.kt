package arc.window.sdl

import arc.DriverLifetime
import arc.window.WindowHandler
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lwjgl.sdl.SDLEvents
import org.lwjgl.sdl.SDLInit
import org.lwjgl.sdl.SDLVideo
import org.lwjgl.sdl.SDL_Event
import org.lwjgl.system.MemoryStack

class SdlWindowTest {

    @Test
    fun roundTripsUnicodeClipboard() {
        val window = TestWindow()
        try {
            window.create()
            check(SDLVideo.SDL_GetCurrentVideoDriver() == "dummy")

            val text = "Arc — Привет 🌐"
            window.clipboardText = text
            assertEquals(text, window.clipboardText)
            window.clipboardText = ""
            assertEquals("", window.clipboardText)
        } finally {
            window.close()
        }
        assertEquals(0, SDLInit.SDL_WasInit(SDLInit.SDL_INIT_VIDEO))
    }

    @Test
    fun routesEventsByWindowId() {
        val first = TestWindow()
        val second = TestWindow()
        try {
            first.create()
            second.create()
            MemoryStack.stackPush().use { stack ->
                val event = SDL_Event.calloc(stack)
                event.window().type(SDLEvents.SDL_EVENT_WINDOW_CLOSE_REQUESTED).windowID(second.id)
                check(SDLEvents.SDL_PushEvent(event))
            }

            first.pollEvents()
            assertTrue(second.shouldClose())
            assertFalse(first.shouldClose())
            second.close()
            assertEquals(SDLInit.SDL_INIT_VIDEO, SDLInit.SDL_WasInit(SDLInit.SDL_INIT_VIDEO))
            first.pollEvents()
        } finally {
            second.close()
            first.close()
        }
        assertEquals(0, SDLInit.SDL_WasInit(SDLInit.SDL_INIT_VIDEO))
    }

    @Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
    private class TestWindow : SdlWindow("S06", object : WindowHandler {}, 320, 240, true) {

        override var isVsync = false

        override fun configureWindow() = 0L

        override fun attachContext(lifetime: DriverLifetime) = Unit
    }
}
