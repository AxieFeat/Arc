package arc.graphics

/**
 * Comparison between the incoming value and the stored depth or stencil value.
 */
enum class CompareFunction {

    /**
     * Always fails.
     */
    NEVER,

    /**
     * Passes when the incoming value is smaller.
     */
    LESS,

    /**
     * Passes when values match.
     */
    EQUAL,

    /**
     * Passes when the incoming value is no larger.
     */
    LESS_OR_EQUAL,

    /**
     * Passes when the incoming value is larger.
     */
    GREATER,

    /**
     * Passes when values differ.
     */
    NOT_EQUAL,

    /**
     * Passes when the incoming value is no smaller.
     */
    GREATER_OR_EQUAL,

    /**
     * Always passes.
     */
    ALWAYS
}
