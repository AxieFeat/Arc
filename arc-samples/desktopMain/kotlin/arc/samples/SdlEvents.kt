package arc.samples

import arc.input.KeyCode
import arc.window.FocusEvent
import arc.window.KeyAction
import arc.window.KeyboardEvent
import arc.window.PointerMotion
import arc.window.WindowEvent
import arc.window.sdl.SdlKeys
import org.lwjgl.sdl.SDLError.SDL_GetError
import org.lwjgl.sdl.SDLEvents
import org.lwjgl.sdl.SDLKeycode
import org.lwjgl.sdl.SDLMouse
import org.lwjgl.sdl.SDL_Event
import org.lwjgl.system.MemoryStack

/**
 * Replay through SDL's native queue without sending OS keystrokes or moving the cursor.
 */
internal class SdlEvents(private val id: Int) {

    private var last: PointerMotion? = null

    fun post(event: WindowEvent) {
        when (event) {
            is KeyboardEvent -> key(KeyCode.fromPhysicalId(event.physicalCode), event.action)
            is PointerMotion -> motion(event)
            is FocusEvent -> focus(event.focused)
            else -> error("Unsupported camera event $event")
        }
    }

    fun focus(focused: Boolean) {
        last = null
        window(if (focused) SDLEvents.SDL_EVENT_WINDOW_FOCUS_GAINED else SDLEvents.SDL_EVENT_WINDOW_FOCUS_LOST)
    }

    fun window(type: Int) = push {
        it.window().type(type).windowID(id)
    }

    fun key(code: KeyCode, action: KeyAction) = push {
        val type = if (action == KeyAction.RELEASE) SDLEvents.SDL_EVENT_KEY_UP else SDLEvents.SDL_EVENT_KEY_DOWN
        if (code == KeyCode.KEY_E && action == KeyAction.PRESS) last = null

        it.key().type(type).windowID(id).scancode(SdlKeys.token(code))
            .key(if (code == KeyCode.KEY_W) 'ц'.code else code.char?.code ?: 0)
            .mod(SDLKeycode.SDL_KMOD_LSHIFT.toShort())
            .repeat(action == KeyAction.REPEAT)
            .down(action != KeyAction.RELEASE)
    }

    private fun motion(event: PointerMotion) {
        val previous = last ?: event
        last = event
        push {
            it.motion().type(SDLEvents.SDL_EVENT_MOUSE_MOTION).windowID(id)
                .x(event.x.toFloat())
                .y(event.y.toFloat())
                .xrel((event.x - previous.x).toFloat())
                .yrel((event.y - previous.y).toFloat())
        }
    }

    fun button(pressed: Boolean) = push {
        val type = if (pressed) SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN else SDLEvents.SDL_EVENT_MOUSE_BUTTON_UP
        it.button().type(type).windowID(id).button(SDLMouse.SDL_BUTTON_RIGHT.toByte()).down(pressed)
    }

    fun wheel() = push {
        it.wheel().type(SDLEvents.SDL_EVENT_MOUSE_WHEEL).windowID(id).x(1f).y(2f).direction(SDLMouse.SDL_MOUSEWHEEL_FLIPPED)
    }

    fun text(value: String, poll: () -> Unit) {
        // Keep the UTF-8 bytes alive through the native poll.
        MemoryStack.stackPush().use { stack ->
            val bytes = stack.UTF8(value)
            push { it.text().type(SDLEvents.SDL_EVENT_TEXT_INPUT).windowID(id).text(bytes) }
            poll()
        }
    }

    private inline fun push(fill: (SDL_Event) -> Unit) {
        MemoryStack.stackPush().use { stack ->
            val event = SDL_Event.calloc(stack)
            fill(event)
            check(SDLEvents.SDL_PushEvent(event)) { "SDL_PushEvent failed: ${SDL_GetError()}" }
        }
    }
}
