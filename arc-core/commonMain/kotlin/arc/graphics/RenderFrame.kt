package arc.graphics

/**
 * Borrowed view of the current frame. Valid only inside the frame callback.
 */
interface RenderFrame {

    /**
     * Monotonic timestamp supplied by the host.
     */
    val timeNanos: Long

    /**
     * Time since the last frame in seconds. Zero on the first frame and after a discontinuity.
     */
    val deltaSeconds: Double

    /**
     * Current drawable width in pixels.
     */
    val width: Int

    /**
     * Current drawable height in pixels.
     */
    val height: Int

    /**
     * Generation of the drawable acquired for this frame.
     */
    val surfaceGeneration: Long

    /**
     * Generation of the device that owns the resources used by this frame.
     */
    val deviceGeneration: Long
}
