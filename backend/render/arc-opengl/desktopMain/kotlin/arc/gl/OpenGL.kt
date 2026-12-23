package arc.gl

import arc.ArcRuntime
import arc.gl.graphics.GlContextIdentity
import arc.gl.graphics.GlRenderContext
import arc.graphics.GraphicsDriver
import arc.graphics.RenderContext
import arc.util.provider.ObjectProvider
import arc.window.OpenGLSurfaceRequest
import arc.window.defaultWindowDriver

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
     * Reinstall the original capabilities to resume a still-live context and its Arc resources.
     *
     * @return Render context associated with the current thread.
     */
    @JvmStatic
    fun currentRenderContext(): RenderContext {
        checkNotNull(GlContextIdentity.state()) { "A graphics context must be current" }
        return GlRenderContext
    }

    /**
     * Releases Arc's device buffers, cached vertex arrays and tracked state for the current host context.
     * Close application-owned resources and render passes first, on their creating thread. This does
     * not destroy the native context or clear LWJGL capabilities. A later use starts a new generation.
     */
    @JvmStatic
    fun releaseCurrentRenderContext() {
        GlRenderContext.releaseCurrent()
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
