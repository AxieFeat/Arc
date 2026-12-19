package arc.window

/**
 * Selects a window factory for a graphics driver's presentation requirements.
 * Negotiation must not initialize a native library or allocate a window.
 */
interface WindowDriver {

    /**
     * Stable identifier used in configuration and diagnostics.
     */
    val id: String

    /**
     * Return null for an unsupported surface. The factory prepares an adapter whose [Window.create]
     * opens the window. An externally owned adapter can leave creation and destruction to its host.
     *
     * @param request Surface requirements supplied by the graphics backend.
     *
     * @return Window factory, or null if the surface is unsupported.
     */
    fun factory(request: SurfaceRequest): Window.Factory?
}
