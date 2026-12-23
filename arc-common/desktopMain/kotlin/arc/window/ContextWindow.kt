package arc.window

/**
 * The window driver makes the requested context current during [create].
 */
interface ContextWindow : Window {

    /**
     * The external host has made the context current and installed its LWJGL capabilities.
     */
    val externalContext: Boolean get() = false

    /**
     * Deliver input before drawing. A resize during delivery can change the drawable state.
     *
     * @return True if the window is still open and its surface is drawable after event processing.
     */
    fun prepareFrame(): Boolean {
        if (shouldClose()) return false
        if (metrics.drawable) pollEvents() else waitEvents()
        return !shouldClose() && metrics.drawable
    }

    fun swapBuffers()
}
