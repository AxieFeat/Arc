package arc.math

import korlibs.math.geom.Vector3F
import kotlin.math.abs

/**
 * Finds a forward hit with an ordered triangle, including its boundary.
 *
 * Both face orientations are accepted unless [cullBackFaces] is set. The direction need
 * not be normalized. Parallel, coplanar, degenerate and nonfinite triangles/rays miss.
 * A hit on the ray origin has parameter zero; a stationary ray misses.
 *
 * The dominant ray axis is projected away in double precision. Shared edges use the
 * same two products in opposite order, avoiding a fixed world-scale epsilon.
 *
 * @param first First triangle vertex.
 * @param second Second triangle vertex.
 * @param third Third triangle vertex.
 * @param maxParameter Inclusive upper parameter limit (positive infinity for unbounded rays).
 * @param cullBackFaces Reject triangles whose ordered normal faces along the ray.
 * @return Hit with barycentric interpolation weights or null on a miss.
 * @throws IllegalArgumentException If [maxParameter] is negative or NaN.
 */
fun Ray.intersectTriangle(
    first: Vector3F,
    second: Vector3F,
    third: Vector3F,
    maxParameter: Double = Double.POSITIVE_INFINITY,
    cullBackFaces: Boolean = false
): RayTriangleHit? {
    require(maxParameter >= 0.0) { "Maximum ray parameter must be nonnegative" }
    val start = origin
    val delta = direction
    if (!hasFiniteCoordinates(start, delta, first, second, third)) return null

    val axis = dominantAxis(delta)
    val depth = delta[axis].toDouble()
    if (depth == 0.0) return null
    val nextAxis = (axis + 1) % 3
    val lastAxis = (axis + 2) % 3
    val horizontal = if (depth < 0.0) lastAxis else nextAxis
    val vertical = if (depth < 0.0) nextAxis else lastAxis
    val shearX = delta[horizontal].toDouble() / depth
    val shearY = delta[vertical].toDouble() / depth

    val firstZ = first[axis].toDouble() - start[axis]
    val secondZ = second[axis].toDouble() - start[axis]
    val thirdZ = third[axis].toDouble() - start[axis]
    val firstX = first[horizontal].toDouble() - start[horizontal] - shearX * firstZ
    val firstY = first[vertical].toDouble() - start[vertical] - shearY * firstZ
    val secondX = second[horizontal].toDouble() - start[horizontal] - shearX * secondZ
    val secondY = second[vertical].toDouble() - start[vertical] - shearY * secondZ
    val thirdX = third[horizontal].toDouble() - start[horizontal] - shearX * thirdZ
    val thirdY = third[vertical].toDouble() - start[vertical] - shearY * thirdZ

    val firstEdge = thirdX * secondY - thirdY * secondX
    val secondEdge = firstX * thirdY - firstY * thirdX
    val thirdEdge = secondX * firstY - secondY * firstX
    if (!sameEdgeOrientation(firstEdge, secondEdge, thirdEdge)) return null

    val determinant = firstEdge + secondEdge + thirdEdge
    if (determinant == 0.0 || cullBackFaces && determinant < 0.0) return null
    val parameter = (firstEdge * firstZ + secondEdge * secondZ + thirdEdge * thirdZ) / determinant / depth
    if (parameter < 0.0 || parameter > maxParameter) return null

    return RayTriangleHit(
        parameter = maxOf(0.0, parameter),
        firstWeight = firstEdge / determinant,
        secondWeight = secondEdge / determinant,
        thirdWeight = thirdEdge / determinant,
        frontFacing = determinant > 0.0
    )
}

private fun sameEdgeOrientation(first: Double, second: Double, third: Double): Boolean {
    val negative = first < 0.0 || second < 0.0 || third < 0.0
    val positive = first > 0.0 || second > 0.0 || third > 0.0
    return !(negative && positive)
}

private fun hasFiniteCoordinates(
    start: Vector3F,
    direction: Vector3F,
    first: Vector3F,
    second: Vector3F,
    third: Vector3F
): Boolean = start.hasFiniteCoordinates() && direction.hasFiniteCoordinates() &&
    first.hasFiniteCoordinates() && second.hasFiniteCoordinates() && third.hasFiniteCoordinates()

private fun Vector3F.hasFiniteCoordinates(): Boolean = x.isFinite() && y.isFinite() && z.isFinite()

private fun dominantAxis(vector: Vector3F): Int {
    val horizontal = abs(vector.x)
    val vertical = abs(vector.y)
    val depth = abs(vector.z)
    return when {
        horizontal >= vertical && horizontal >= depth -> 0
        vertical >= depth -> 1
        else -> 2
    }
}
