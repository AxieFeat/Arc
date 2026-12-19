package arc.gl

import arc.ArcRuntime
import arc.gl.graphics.GlRenderContext
import arc.graphics.GraphicsDriver
import arc.graphics.RenderContext
import arc.util.provider.ObjectProvider
import arc.window.OpenGLSurfaceRequest
import arc.window.defaultWindowDriver
import org.lwjgl.opengl.GL

/**
 * This object represents OpenGL implementation of engine.
 */
object OpenGL : GraphicsDriver {

    override val id = "opengl"
    override val surface = OpenGLSurfaceRequest(4, 1)

    override fun register(provider: ObjectProvider) {
        GlFactoryProvider.bootstrap(provider)
    }

    /**
     * Render services for an externally owned current OpenGL context after GL.createCapabilities().
     * The caller owns polling/presentation and context lifetime; Application's beginFrame/endFrame are not used.
     * Arc's existing OpenGL provider supports one active context per render thread.
     *
     * @return Render context associated with the current thread.
     */
    @JvmStatic
    fun currentRenderContext(): RenderContext {
        GL.getCapabilities()
        return GlRenderContext
    }

    /**
     * Select OpenGL with its default GLFW window.
     */
    @JvmStatic
    fun preload() {
        ArcRuntime.configure {
            window(defaultWindowDriver("glfw"))
            graphics(OpenGL)
        }
    }
}
