package arc.gles

import arc.ArcRuntime
import arc.graphics.GraphicsDriver
import arc.util.provider.ObjectProvider
import arc.window.OpenGLESSurfaceRequest
import arc.window.defaultWindowDriver

/**
 * This object represents the OpenGL ES implementation of the engine.
 */
object OpenGLES : GraphicsDriver {

    override val id = "opengles"
    override val surface = OpenGLESSurfaceRequest

    override fun register(provider: ObjectProvider) {
        GlesFactoryProvider.bootstrap(provider)
    }

    /**
     * Select OpenGL ES with its default EGL window.
     */
    @JvmStatic
    fun preload() {
        ArcRuntime.configure {
            window(defaultWindowDriver("egl"))
            graphics(OpenGLES)
        }
    }
}
