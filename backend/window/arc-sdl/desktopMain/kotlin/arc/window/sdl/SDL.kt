package arc.window.sdl

import arc.window.OpenGLESSurfaceRequest
import arc.window.OpenGLSurfaceRequest
import arc.window.SurfaceRequest
import arc.window.VulkanSurfaceRequest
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
            OpenGLESSurfaceRequest -> if (Platform.get() == Platform.WINDOWS) SdlEglWindow.Factory else SdlGlWindow.Factory(null)
            else -> null
        }
    }
}

/**
 * Service entry point for desktop applications.
 */
class SdlWindowDriver : WindowDriver by SDL
