package arc.graphics

import arc.util.provider.ObjectProvider
import arc.window.SurfaceRequest

/**
 * Describes a graphics driver before a window or device exists.
 */
interface GraphicsDriver {

    /**
     * Stable identifier used in configuration and diagnostics.
     */
    val id: String

    /**
     * Presentation requirements negotiated with the window driver.
     */
    val surface: SurfaceRequest

    /**
     * Register the application provider and graphics factories in an isolated group.
     * The runtime supplies the negotiated window factory.
     *
     * @param provider Registry of engine factories.
     */
    fun register(provider: ObjectProvider)
}
