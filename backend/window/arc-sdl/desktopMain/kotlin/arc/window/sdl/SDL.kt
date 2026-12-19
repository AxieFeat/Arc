package arc.window.sdl

import arc.window.OpenGLESSurfaceRequest
import arc.window.OpenGLSurfaceRequest
import arc.window.SurfaceRequest
import arc.window.VulkanSurfaceRequest
import arc.window.Win32SurfaceRequest
import arc.window.Window
import arc.window.WindowDriver
import org.lwjgl.system.Platform

/**
 * Negotiate the surface without loading native libraries.
 */
object SDL : WindowDriver {

    override val id = "sdl"

    override fun factory(request: SurfaceRequest): Window.Factory? {
        return when (request) {
            is OpenGLSurfaceRequest -> SdlGlWindow.Factory(request)
            VulkanSurfaceRequest -> SdlVkWindow.Factory
            Win32SurfaceRequest -> if (Platform.get() == Platform.WINDOWS) SdlWin32Window.Factory else null
            OpenGLESSurfaceRequest -> if (Platform.get() == Platform.WINDOWS) SdlEglWindow.Factory else SdlGlWindow.Factory(null)
            else -> null
        }
    }
}

/**
 * Service entry point for desktop applications.
 */
class SdlWindowDriver : WindowDriver by SDL
