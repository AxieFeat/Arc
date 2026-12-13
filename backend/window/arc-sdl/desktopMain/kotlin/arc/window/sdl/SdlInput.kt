package arc.window.sdl

import arc.input.KeyCode
import arc.input.KeyType
import arc.window.KeyAction
import arc.window.KeyModifiers
import arc.window.KeyboardEvent
import arc.window.PointerBoundary
import arc.window.PointerButton
import arc.window.PointerMotion
import arc.window.PointerWheel
import arc.window.UnicodeCommit
import korlibs.math.geom.Vector2F
import org.lwjgl.sdl.SDLEvents
import org.lwjgl.sdl.SDLKeyboard
import org.lwjgl.sdl.SDLKeycode
import org.lwjgl.sdl.SDLMouse
import org.lwjgl.sdl.SDL_Event
import org.lwjgl.sdl.SDL_KeyboardEvent
import org.lwjgl.sdl.SDL_MouseButtonEvent
import org.lwjgl.sdl.SDL_MouseMotionEvent
import org.lwjgl.sdl.SDL_MouseWheelEvent

internal class SdlInput(private val window: SdlWindow) {

    private val events get() = window.events
    private val id get() = window.id.toLong()

    fun isPressed(key: KeyCode): Boolean {
        val token = SdlKeys.token(key)
        if (token == 0) return false

        return when (key.keyType) {
            KeyType.KEY -> SDLKeyboard.SDL_GetKeyboardFocus() == window.handle &&
                SDLKeyboard.SDL_GetKeyboardState()?.get(token)?.toInt() == 1
            KeyType.MOUSE -> SDLMouse.SDL_GetMouseFocus() == window.handle &&
                SDLMouse.SDL_GetMouseState(null, null) and (1 shl (token - 1)) != 0
            KeyType.UNKNOWN -> false
        }
    }

    fun receive(event: SDL_Event) {
        when (event.type()) {
            SDLEvents.SDL_EVENT_KEY_DOWN, SDLEvents.SDL_EVENT_KEY_UP -> {
                key(event.key())
            }
            SDLEvents.SDL_EVENT_MOUSE_MOTION -> {
                motion(event.motion())
            }
            SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN, SDLEvents.SDL_EVENT_MOUSE_BUTTON_UP -> {
                button(event.button())
            }
            SDLEvents.SDL_EVENT_MOUSE_WHEEL -> {
                wheel(event.wheel())
            }
            SDLEvents.SDL_EVENT_TEXT_INPUT -> {
                val text = event.text().textString() ?: return
                events.enqueue(UnicodeCommit(text, events.nextSequence(), event.common().timestamp(), id))
            }
            SDLEvents.SDL_EVENT_WINDOW_MOUSE_ENTER, SDLEvents.SDL_EVENT_WINDOW_MOUSE_LEAVE -> {
                val entered = event.type() == SDLEvents.SDL_EVENT_WINDOW_MOUSE_ENTER
                events.enqueue(PointerBoundary(entered, events.nextSequence(), event.common().timestamp(), id))
            }
        }
    }

    private fun key(event: SDL_KeyboardEvent) {
        val scan = event.scancode()
        val logical = event.key()
        val name = if (Character.isValidCodePoint(logical) && !Character.isISOControl(logical)) {
            Character.toString(logical)
        } else null

        val action = when {
            event.type() == SDLEvents.SDL_EVENT_KEY_UP -> KeyAction.RELEASE
            event.repeat() -> KeyAction.REPEAT
            else -> KeyAction.PRESS
        }
        events.enqueue(
            KeyboardEvent(
                SdlKeys.symbol(scan, name), SdlKeys.key(scan).id, scan, action, modifiers(event.mod()),
                events.nextSequence(), event.timestamp(), id, name
            )
        )
    }

    private fun modifiers(value: Short) = KeyModifiers(
        value.toInt() and SDLKeycode.SDL_KMOD_SHIFT != 0,
        value.toInt() and SDLKeycode.SDL_KMOD_CTRL != 0,
        value.toInt() and SDLKeycode.SDL_KMOD_ALT != 0,
        value.toInt() and SDLKeycode.SDL_KMOD_GUI != 0
    )

    private fun motion(event: SDL_MouseMotionEvent) {
        val relative = if (window.isShowCursor) null else Vector2F(event.xrel(), event.yrel())
        events.enqueue(PointerMotion(event.x().toDouble(), event.y().toDouble(), events.nextSequence(), event.timestamp(), id, relative))
    }

    private fun button(event: SDL_MouseButtonEvent) {
        val action = if (event.type() == SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN) KeyAction.PRESS else KeyAction.RELEASE
        val code = SdlKeys.button(event.button().toInt())
        events.enqueue(
            PointerButton(
                code.id, action, event.x().toDouble(), event.y().toDouble(), modifiers(SDLKeyboard.SDL_GetModState()),
                events.nextSequence(), event.timestamp(), id
            )
        )
    }

    private fun wheel(event: SDL_MouseWheelEvent) {
        val sign = if (event.direction() == SDLMouse.SDL_MOUSEWHEEL_FLIPPED) -1.0 else 1.0
        events.enqueue(
            PointerWheel(
                event.mouse_x().toDouble(), event.mouse_y().toDouble(), event.x() * sign, event.y() * sign,
                events.nextSequence(), event.timestamp(), id
            )
        )
    }
}
