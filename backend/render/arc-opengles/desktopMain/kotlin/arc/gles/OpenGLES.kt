package arc.gles

import arc.ArcRuntime
import arc.gles.graphics.GlesContextIdentity
import arc.gles.graphics.GlesRenderContext
import arc.graphics.RenderContext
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
     * Returns services for an externally owned current GLES context with installed LWJGL capabilities.
     * The host owns polling, presentation and native lifetime. Reinstall the original capabilities to resume.
     *
     * @return Render services for the hosted context.
     */
    @JvmStatic
    fun currentRenderContext(): RenderContext {
        checkNotNull(GlesContextIdentity.state()) { "A graphics context must be current" }
        return GlesRenderContext
    }

    /**
     * Releases Arc's device buffers, cached vertex arrays and tracked state for the current host context.
     * Close application-owned resources and render passes first, on their creating thread. This does
     * not destroy the native context or clear LWJGL capabilities. A later use starts a new generation.
     */
    @JvmStatic
    fun releaseCurrentRenderContext() {
        GlesRenderContext.releaseCurrent()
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
