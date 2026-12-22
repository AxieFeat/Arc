package arc.samples

import arc.input.KeyCode
import arc.input.KeyType
import arc.window.KeySymbol
import arc.window.sdl.SdlKeys
import org.lwjgl.sdl.SDLMouse
import org.lwjgl.sdl.SDLScancode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class SdlKeysTest {

    @Test
    fun roundTripsPhysicalTokens() {
        val unsupported = setOf(KeyCode.ANY, KeyCode.ANY_KEY, KeyCode.ANY_MOUSE, KeyCode.MOUSE_SCROLL, KeyCode.UNKNOWN, KeyCode.KEY_F25)
        for (code in KeyCode.entries) {
            val token = SdlKeys.token(code)
            if (code in unsupported) {
                assertEquals(SDLScancode.SDL_SCANCODE_UNKNOWN, token)
            } else {
                assertNotEquals(code.id, token)
                assertEquals(code, if (code.keyType == KeyType.KEY) SdlKeys.key(token) else SdlKeys.button(token))
            }
        }

        assertEquals(KeyCode.KEY_W, SdlKeys.key(SDLScancode.SDL_SCANCODE_W))
        assertEquals(KeyCode.MOUSE_MIDDLE, SdlKeys.button(SDLMouse.SDL_BUTTON_MIDDLE))
        assertEquals(KeyCode.MOUSE_RIGHT, SdlKeys.button(SDLMouse.SDL_BUTTON_RIGHT))
        assertEquals(KeyCode.UNKNOWN, SdlKeys.key(Int.MAX_VALUE))
        assertEquals(KeyCode.UNKNOWN, SdlKeys.button(0))
        assertEquals(KeySymbol.A, SdlKeys.symbol(SDLScancode.SDL_SCANCODE_W, "a"))
        assertEquals(KeySymbol.UNKNOWN, SdlKeys.symbol(SDLScancode.SDL_SCANCODE_W, "ц"))
    }
}
