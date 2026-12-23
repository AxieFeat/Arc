package arc.samples

import arc.input.GlfwInputEngine
import arc.input.KeyCode
import arc.input.KeyType
import arc.window.KeyAction
import arc.window.KeyModifiers
import arc.window.KeySymbol
import arc.window.KeyboardEvent
import arc.window.VulkanSurfaceRequest
import arc.window.WindowHandler
import arc.window.glfw.GLFW
import arc.window.glfw.GlfwKeys
import org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN
import org.lwjgl.glfw.GLFW.GLFW_KEY_W
import org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class GlfwKeysTest {

    @Test
    fun roundTripsKeysAndButtons() {
        assertEquals(KeyCode.entries.size, KeyCode.entries.map { it.id }.toSet().size)
        for (code in KeyCode.entries) {
            assertEquals(code, KeyCode.fromId(code.id))
            val token = GlfwKeys.token(code)

            if (code in listOf(KeyCode.ANY, KeyCode.ANY_KEY, KeyCode.ANY_MOUSE, KeyCode.MOUSE_SCROLL, KeyCode.UNKNOWN)) {
                assertEquals(GLFW_KEY_UNKNOWN, token)
                assertEquals(KeyCode.UNKNOWN, KeyCode.fromPhysicalId(code.id))
            } else {
                assertNotEquals(code.id, token)
                assertEquals(code, KeyCode.fromPhysicalId(code.id))
                assertEquals(code, KeyCode.fromId(token))
                assertEquals(code, if (code.keyType == KeyType.KEY) GlfwKeys.key(token) else GlfwKeys.button(token))
            }
        }

        assertEquals(KeyCode.KEY_W, GlfwKeys.key(GLFW_KEY_W))
        assertEquals(KeyCode.MOUSE_LEFT, GlfwKeys.button(GLFW_MOUSE_BUTTON_LEFT))
        assertEquals(KeyCode.ANY, KeyCode.fromId(-1))
        assertEquals(KeyCode.UNKNOWN, GlfwKeys.key(GLFW_KEY_UNKNOWN))
        assertEquals(KeyCode.UNKNOWN, GlfwKeys.button(Int.MAX_VALUE))
        assertEquals(KeyCode.UNKNOWN, KeyCode.fromPhysicalId(GLFW_KEY_W))
    }

    @Test
    fun separatesNamesAndTokens() {
        assertEquals(KeySymbol.A, GlfwKeys.symbol(GLFW_KEY_W, "a"))
        assertEquals(KeySymbol.UNKNOWN, GlfwKeys.symbol(GLFW_KEY_W, "ц"))
        assertEquals(KeySymbol.UNKNOWN, GlfwKeys.symbol(GLFW_KEY_W, "Ă"))
        assertEquals(KeySymbol.ENTER, GlfwKeys.symbol(GlfwKeys.token(KeyCode.KEY_ENTER), null))
    }

    @Test
    fun facadeUsesWindowEvents() {
        val factory = checkNotNull(GLFW.factory(VulkanSurfaceRequest))
        val window = factory.create("Input", object : WindowHandler {}, 320, 240, false)
        val events = window.events
        val initial = events.listenerCount

        try {
            GlfwInputEngine.hook(window)
            GlfwInputEngine.hook(window)
            assertEquals(initial + 1, events.listenerCount)

            val code = GlfwKeys.key(GLFW_KEY_W)
            events.enqueue(KeyboardEvent(KeySymbol.UNKNOWN, code.id, 17, KeyAction.PRESS, KeyModifiers(), events.nextSequence(), 0, 1))
            events.drain()
            assertTrue(GlfwInputEngine.keyboard.isPressed(KeyCode.KEY_W))
            assertFalse(GlfwInputEngine.physicalKeyboard.isPressed(KeyCode.KEY_W))

            GlfwInputEngine.unhook()
            assertEquals(initial, events.listenerCount)
            GlfwInputEngine.hook(window)
            window.close()
            assertFalse(GlfwInputEngine.keyboard.isPressed(KeyCode.KEY_W))
            assertEquals(0, events.listenerCount)
        } finally {
            GlfwInputEngine.unhook()
            window.close()
        }
    }
}
