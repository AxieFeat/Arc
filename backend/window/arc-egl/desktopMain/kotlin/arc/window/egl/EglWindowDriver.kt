package arc.window.egl

import arc.window.OpenGLESSurfaceRequest
import arc.window.SurfaceRequest
import arc.window.Window
import arc.window.WindowDriver

/**
 * Selects the EGL adapter without initializing EGL or GLFW during driver discovery.
 */
class EglWindowDriver : WindowDriver {

    override val id = "egl"

    override fun factory(request: SurfaceRequest): Window.Factory? {
        return if (request == OpenGLESSurfaceRequest) EglGlesWindow.Factory else null
    }
}
