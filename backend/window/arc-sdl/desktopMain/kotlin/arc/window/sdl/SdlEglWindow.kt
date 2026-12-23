package arc.window.sdl

import arc.DriverLifetime
import arc.window.ContextWindow
import arc.window.Window
import arc.window.WindowHandler
import arc.window.egl.EglContext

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
        lifetime.defer { context.close() }
        context.create(win32Handle())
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
