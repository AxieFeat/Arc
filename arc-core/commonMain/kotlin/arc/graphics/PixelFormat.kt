package arc.graphics

/**
 * GPU pixel representation, independent of the source file encoding.
 */
enum class PixelFormat {

    /**
     * Four linear eight-bit color channels.
     */
    RGBA8,

    /**
     * Four half-precision floating-point channels.
     */
    RGBA16F,

    /**
     * A combined depth and stencil attachment.
     */
    DEPTH_STENCIL
}
