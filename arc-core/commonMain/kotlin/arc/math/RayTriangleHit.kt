package arc.math

/**
 * A forward intersection with an ordered triangle.
 *
 * @property parameter Ray parameter (world distance only for a unit direction).
 * @property firstWeight Barycentric weight of the first vertex.
 * @property secondWeight Barycentric weight of the second vertex.
 * @property thirdWeight Barycentric weight of the third vertex.
 * @property frontFacing Whether the ordered normal faces against the ray.
 */
data class RayTriangleHit(
    val parameter: Double,
    val firstWeight: Double,
    val secondWeight: Double,
    val thirdWeight: Double,
    val frontFacing: Boolean
)
