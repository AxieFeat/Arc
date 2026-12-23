package arc.graphics

/**
 * Factors applied to source or destination color during blending.
 */
enum class BlendFactor {

    /**
     * Multiplies by zero.
     */
    ZERO,

    /**
     * Keeps the value unchanged.
     */
    ONE,

    /**
     * Multiplies by source color.
     */
    SOURCE_COLOR,

    /**
     * Multiplies by the complement of source color.
     */
    ONE_MINUS_SOURCE_COLOR,

    /**
     * Multiplies by destination color.
     */
    DESTINATION_COLOR,

    /**
     * Multiplies by the complement of destination color.
     */
    ONE_MINUS_DESTINATION_COLOR,

    /**
     * Multiplies by source alpha.
     */
    SOURCE_ALPHA,

    /**
     * Multiplies by the complement of source alpha.
     */
    ONE_MINUS_SOURCE_ALPHA,

    /**
     * Multiplies by destination alpha.
     */
    DESTINATION_ALPHA,

    /**
     * Multiplies by the complement of destination alpha.
     */
    ONE_MINUS_DESTINATION_ALPHA
}
