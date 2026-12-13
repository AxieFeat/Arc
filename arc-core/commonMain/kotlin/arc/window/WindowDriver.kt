package arc.window

/**
 * Selects a window factory for a graphics driver's presentation requirements.
 * Negotiation must not initialize a native library or allocate a window.
 */
interface WindowDriver {

    /** Stable identifier used in configuration and diagnostics. */
    val id: String

    /**
     * Return null for an unsupported surface. The factory prepares an adapter whose [Window.create]
     * opens the window. An externally owned adapter can leave creation and destruction to its host.
     */
    fun factory(request: SurfaceRequest): Window.Factory?
}

/**
 * Window properties required before creating the presentation surface.
 * Drivers can define additional request types without changing the catalog.
 */
interface SurfaceRequest
