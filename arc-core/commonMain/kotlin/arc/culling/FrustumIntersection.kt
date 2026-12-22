package arc.culling

/**
 * Conservative classification of bounds against a view frustum.
 */
enum class FrustumIntersection {

    /** Bounds lie entirely outside at least one clip plane. */
    OUTSIDE,

    /** Bounds may be visible, but are not proven entirely inside. */
    INTERSECTING,

    /** Every point in the bounds lies inside or on every clip plane. */
    INSIDE
}
