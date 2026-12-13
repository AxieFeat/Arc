package arc.window

/**
 * Provides a drawable surface on its owning thread. The host owns the surface and graphics resources.
 * A host may be embedded in a UI without a native window handle or a blocking event loop.
 */
interface SurfaceHost {

    /**
     * Width of the drawable in physical pixels.
     */
    val width: Int

    /**
     * Height of the drawable in physical pixels.
     */
    val height: Int

    /**
     * Whether the host can acquire a drawable on the current tick.
     */
    val isAvailable: Boolean

    /**
     * Identity of the current drawable. A replacement can keep the same device.
     */
    val surfaceGeneration: Long get() = 0L

    /**
     * Identity of the graphics device. Zero denotes a host without generation tracking.
     */
    val deviceGeneration: Long get() = 0L

    /**
     * Awaits any platform-specific initialization before the session accepts frames.
     * Hosts with a ready device can return immediately, even while the surface is unavailable.
     */
    suspend fun prepare() {}

    /**
     * Allows a polling host to receive restore and resume events on a skipped tick.
     */
    fun onIdle() {}

    /**
     * Opens a frame on the current drawable. If this fails, no matching end is required.
     */
    fun beginFrame()

    /**
     * Completes the open frame and presents it once.
     */
    fun endFrame()
}
