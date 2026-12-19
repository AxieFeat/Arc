package arc.graphics

/**
 * Combines factored source and destination values.
 */
enum class BlendEquation {

    /**
     * Adds source and destination.
     */
    ADD,

    /**
     * Subtracts destination from source.
     */
    SUBTRACT,

    /**
     * Subtracts source from destination.
     */
    REVERSE_SUBTRACT,

    /**
     * Selects the smaller value.
     */
    MIN,

    /**
     * Selects the larger value.
     */
    MAX
}
