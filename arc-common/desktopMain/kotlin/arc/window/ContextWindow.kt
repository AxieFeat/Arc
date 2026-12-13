package arc.window

/**
 * The window driver makes the requested context current during [create].
 */
interface ContextWindow : Window {

    /**
     * The external host has made the context current and installed its LWJGL capabilities.
     */
    val externalContext: Boolean get() = false

    fun swapBuffers()
}

/**
 * An already initialized context owned by an external host. Polling and presentation can
 * be delegated to Arc independently. The host always retains ownership of the window.
 */
class ExternalContextWindow(
    window: Window,
    private val poll: () -> Unit = {},
    private val present: () -> Unit = {}
) : ContextWindow, Window by window {

    override val externalContext = true

    override fun create() = Unit
    override fun pollEvents() = poll()
    override fun swapBuffers() = present()
    override fun close() = Unit
}

/**
 * Desktop OpenGL version requested before the window is created.
 */
data class OpenGLSurfaceRequest(val major: Int, val minor: Int) : SurfaceRequest

data object OpenGLESSurfaceRequest : SurfaceRequest
