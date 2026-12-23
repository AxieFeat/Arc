package arc.window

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
    override fun waitEvents(timeout: Double) = poll()
    override fun swapBuffers() = present()
    override fun close() = Unit
}
