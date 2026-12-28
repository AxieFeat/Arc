package arc.graphics

/**
 * Synchronous access to the current framebuffer on its owning render thread.
 * Keep the context current for the entire call and discard this access on context release.
 * Bind the same live single-sample target for reading and drawing before inspection.
 * Readbacks can stall rendering. Arrays belong to the caller, with tight rows starting at the top left.
 */
public interface FramebufferAccess {

    /**
     * Active renderer description from the current device.
     */
    public val renderer: String

    /**
     * Active device vendor reported by the driver.
     */
    public val vendor: String

    /**
     * Inspects the physical storage of color attachment zero.
     *
     * @param target Bound source covering the full capture extent.
     *
     * @return Observed linear RGBA8 or RGBA16F format.
     *
     * @throws IllegalArgumentException If the target is foreign, multisampled or lacks the required format.
     * @throws IllegalStateException If ownership, bindings, storage or transfer state is invalid.
     */
    @Throws(IllegalArgumentException::class, IllegalStateException::class)
    public fun colorFormat(target: RenderTarget): PixelFormat

    /**
     * Reads normalized RGBA8 attachment zero.
     *
     * @param target Bound source covering the full capture extent.
     *
     * @return Interleaved red, green, blue and alpha bytes interpreted as unsigned.
     *
     * @throws IllegalArgumentException If the target is foreign, multisampled or lacks the required format.
     * @throws IllegalStateException If ownership, bindings, storage or transfer state is invalid.
     * @throws ArithmeticException If the byte count exceeds the supported allocation range.
     */
    @Throws(IllegalArgumentException::class, IllegalStateException::class, ArithmeticException::class)
    public fun readRgba8(target: RenderTarget): ByteArray

    /**
     * Reads stored depth without reversing the projection.
     *
     * @param target Bound source covering the full capture extent.
     *
     * @return One depth value in ``0..1`` per pixel.
     *
     * @throws IllegalArgumentException If the target is foreign, multisampled or lacks the required format.
     * @throws IllegalStateException If ownership, bindings, storage or transfer state is invalid.
     * @throws ArithmeticException If the byte count exceeds the supported allocation range.
     */
    @Throws(IllegalArgumentException::class, IllegalStateException::class, ArithmeticException::class)
    public fun readDepth(target: RenderTarget): FloatArray

    /**
     * Reads linear RGBA16F attachment zero without clamping or tone mapping.
     *
     * @param target Bound source covering the full capture extent.
     *
     * @return Interleaved red, green, blue and alpha samples expanded to full precision.
     *
     * @throws IllegalArgumentException If the target is foreign, multisampled or lacks the required format.
     * @throws IllegalStateException If ownership, bindings, storage or transfer state is invalid.
     * @throws ArithmeticException If the byte count exceeds the supported allocation range.
     */
    @Throws(IllegalArgumentException::class, IllegalStateException::class, ArithmeticException::class)
    public fun readLinearRgba(target: RenderTarget): FloatArray

    /**
     * Reads linear RGBA16F once and reports measurements from that same transfer.
     *
     * @param target Bound source covering the full capture extent.
     *
     * @return Caller-owned samples and the verified transfer observations.
     *
     * @throws IllegalArgumentException If the target is foreign, multisampled or lacks the required format.
     * @throws IllegalStateException If ownership, bindings, storage, transfer or restoration checks fail.
     * @throws ArithmeticException If the byte count exceeds the supported allocation range.
     */
    @Throws(IllegalArgumentException::class, IllegalStateException::class, ArithmeticException::class)
    public fun readLinearRgbaWithEvidence(target: RenderTarget): LinearReadback

    /**
     * Restores the previous automatic linear to sRGB conversion setting even when drawing fails.
     * Nested calls are allowed. The destination must support sRGB for conversion to take effect.
     *
     * @param T Result type of the drawing operation.
     * @param enabled Whether to request automatic conversion on writes.
     * @param block Drawing operation that keeps this context current.
     *
     * @return Result of the drawing operation.
     *
     * @throws IllegalStateException If the owning context is no longer current.
     */
    @Throws(IllegalStateException::class)
    public fun <T> withSrgbWrites(enabled: Boolean, block: () -> T): T
}
