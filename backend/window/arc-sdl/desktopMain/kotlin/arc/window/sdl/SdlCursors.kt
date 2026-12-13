package arc.window.sdl

import arc.window.CursorShape
import org.lwjgl.sdl.SDLMouse
import org.lwjgl.system.MemoryUtil.NULL

internal class SdlCursors : AutoCloseable {

    private val cursors = mutableMapOf<CursorShape, Long>()
    private var selected = CursorShape.DEFAULT

    fun select(shape: CursorShape) {
        SdlRuntime.checkThread()
        val cursor = if (shape == CursorShape.DEFAULT) {
            SDLMouse.SDL_GetDefaultCursor()
        } else {
            cursors.getOrPut(shape) {
                val value = SDLMouse.SDL_CreateSystemCursor(systemCursor(shape))
                checkSdl(value != NULL, "SDL_CreateSystemCursor")
                value
            }
        }
        checkSdl(SDLMouse.SDL_SetCursor(cursor), "SDL_SetCursor")
        selected = shape
    }

    fun restore() {
        // SDL has one active cursor shared by all windows.
        select(selected)
    }

    private fun systemCursor(shape: CursorShape) = when (shape) {
        CursorShape.POINTER -> SDLMouse.SDL_SYSTEM_CURSOR_POINTER
        CursorShape.TEXT -> SDLMouse.SDL_SYSTEM_CURSOR_TEXT
        CursorShape.CROSSHAIR -> SDLMouse.SDL_SYSTEM_CURSOR_CROSSHAIR
        CursorShape.RESIZE_HORIZONTAL -> SDLMouse.SDL_SYSTEM_CURSOR_EW_RESIZE
        CursorShape.RESIZE_VERTICAL -> SDLMouse.SDL_SYSTEM_CURSOR_NS_RESIZE
        CursorShape.DEFAULT -> SDLMouse.SDL_SYSTEM_CURSOR_DEFAULT
    }

    override fun close() {
        if (SDLMouse.SDL_GetCursor() in cursors.values) SDLMouse.SDL_SetCursor(SDLMouse.SDL_GetDefaultCursor())
        cursors.values.forEach(SDLMouse::SDL_DestroyCursor)
        cursors.clear()
    }
}
