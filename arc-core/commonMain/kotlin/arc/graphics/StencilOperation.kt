package arc.graphics

/**
 * Updates a stencil value after testing a fragment.
 */
enum class StencilOperation {

    /**
     * Preserves the stored value.
     */
    KEEP,

    /**
     * Writes zero.
     */
    ZERO,

    /**
     * Writes the stencil reference.
     */
    REPLACE,

    /**
     * Increments, stopping at the maximum value.
     */
    INCREMENT_CLAMP,

    /**
     * Decrements, stopping at zero.
     */
    DECREMENT_CLAMP,

    /**
     * Inverts every stencil bit.
     */
    INVERT,

    /**
     * Increments with wraparound.
     */
    INCREMENT_WRAP,

    /**
     * Decrements with wraparound.
     */
    DECREMENT_WRAP
}
