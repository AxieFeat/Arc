package arc.window.glfw

import arc.window.OpenGLSurfaceRequest
import arc.window.SurfaceRequest
import arc.window.VulkanSurfaceRequest
import arc.window.Win32SurfaceRequest
import arc.window.Window
import arc.window.WindowDriver
import org.lwjgl.system.Platform

/**
 * Negotiates a window factory without loading GLFW or opening a native window.
 */
object GLFW : WindowDriver {

    override val id = "glfw"

    override fun factory(request: SurfaceRequest): Window.Factory? {
        return when (request) {
            is OpenGLSurfaceRequest -> GlfwGlWindow.Factory(request)
            VulkanSurfaceRequest -> GlfwVkWindow.Factory
            Win32SurfaceRequest -> if (Platform.get() == Platform.WINDOWS) GlfwWin32Window.Factory else null
            else -> null
        }
    }
}

/**
 * Entry point for desktop applications using the default window driver.
 */
class GlfwWindowDriver : WindowDriver by GLFW
