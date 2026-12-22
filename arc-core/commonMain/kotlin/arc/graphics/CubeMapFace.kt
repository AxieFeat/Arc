package arc.graphics

/**
 * Cube-map directions in positive-X, negative-X, positive-Y, negative-Y, positive-Z, negative-Z order.
 * @property index Stable [Subresource.face] index, not a native graphics constant.
 */
enum class CubeMapFace(val index: Int) {

    /** Face looking along positive X. */
    POSITIVE_X(0),

    /** Face looking along negative X. */
    NEGATIVE_X(1),

    /** Face looking along positive Y. */
    POSITIVE_Y(2),

    /** Face looking along negative Y. */
    NEGATIVE_Y(3),

    /** Face looking along positive Z. */
    POSITIVE_Z(4),

    /** Face looking along negative Z. */
    NEGATIVE_Z(5)
}
