package arc.window.sdl

import arc.DriverLifetime
import arc.window.Win32Window
import arc.window.Window
import arc.window.WindowHandler
import org.lwjgl.sdl.SDLProperties
import org.lwjgl.sdl.SDLVideo

internal class SdlWin32Window(
    name: String,
    handler: WindowHandler,
    width: Int,
    height: Int,
    isResizable: Boolean
) : SdlWindow(name, handler, width, height, isResizable), Win32Window {

    override var isVsync = true

    override val hwnd get() = win32Handle()

    override fun configureWindow() = 0L

    override fun attachContext(lifetime: DriverLifetime) = Unit

    object Factory : Window.Factory {

        override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
            return SdlWin32Window(name, handler, width, height, isResizable)
        }
    }
}

internal fun SdlWindow.win32Handle(): Long {
    check(handle != 0L)
    val properties = SDLVideo.SDL_GetWindowProperties(handle)
    val hwnd = SDLProperties.SDL_GetPointerProperty(properties, SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0L)
    checkSdl(hwnd != 0L, "SDL_GetPointerProperty(HWND)")
    return hwnd
}
