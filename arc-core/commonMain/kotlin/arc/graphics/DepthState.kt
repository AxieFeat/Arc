package arc.graphics

/**
 * Controls depth testing and depth attachment writes independently.
 *
 * @property testEnabled Enables the depth comparison.
 * @property writeEnabled Allows depth writes for passing fragments.
 * @property comparison Comparison used when testing is enabled.
 */
data class DepthState(
    val testEnabled: Boolean = false,
    val writeEnabled: Boolean = false,
    val comparison: CompareFunction = CompareFunction.LESS,
)
