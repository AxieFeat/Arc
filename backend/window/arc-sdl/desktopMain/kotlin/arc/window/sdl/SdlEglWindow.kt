package arc.window.sdl

import arc.DriverLifetime
import arc.window.ContextWindow
import arc.window.Window
import arc.window.WindowHandler
import arc.window.egl.EglContext
import org.lwjgl.sdl.SDLProperties
import org.lwjgl.sdl.SDLVideo

internal class SdlEglWindow(
    name: String,
    handler: WindowHandler,
    width: Int,
    height: Int,
    isResizable: Boolean
) : SdlWindow(name, handler, width, height, isResizable), ContextWindow {

    private val context = EglContext()

    override var isVsync: Boolean
        get() = context.isVsync
        set(value) {
            context.isVsync = value
        }

    override fun configureWindow() = 0L

    override fun attachContext(lifetime: DriverLifetime) {
        val properties = SDLVideo.SDL_GetWindowProperties(handle)
        val hwnd = SDLProperties.SDL_GetPointerProperty(properties, SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0L)
        checkSdl(hwnd != 0L, "SDL_GetPointerProperty(HWND)")

        lifetime.defer { context.close() }
        context.create(hwnd)
    }

    override fun prepareFrame(): Boolean {
        if (!super.prepareFrame()) return false
        context.resize(width, height)
        return true
    }

    override fun swapBuffers() = context.swapBuffers()

    object Factory : Window.Factory {

        override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
            return SdlEglWindow(name, handler, width, height, isResizable)
        }
    }
}
