package arc.input.mouse

import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector2F
import korlibs.math.geom.Vector3F
import kotlin.math.abs
import kotlin.math.sqrt

internal const val PLANE_WIDTH = 20f
internal const val PLANE_HEIGHT = 10f
internal val OUTSIDE = Vector2F(-1f, -1f)
private const val PARALLEL_EPSILON = 1e-6f

// Intersect the two transformed edges of the display in world space. This also handles shear.
internal fun displayPoint(matrix: Matrix4, origin: Vector3F, direction: Vector3F, width: Int, height: Int): Vector2F {
    if (width <= 0 || height <= 0) return OUTSIDE

    val x = Vector3F(matrix.v00, matrix.v10, matrix.v20) * PLANE_WIDTH
    val y = Vector3F(matrix.v01, matrix.v11, matrix.v21) * PLANE_HEIGHT
    val p = cross(direction, y)
    val determinant = dot(x, p)
    val scale = sqrt(x.lengthSquared * y.lengthSquared * direction.lengthSquared)
    if (!scale.isFinite() || abs(determinant) <= PARALLEL_EPSILON * scale) return OUTSIDE

    val offset = origin - Vector3F(matrix.v03, matrix.v13, matrix.v23)
    val q = cross(offset, x)
    val distance = dot(y, q) / determinant
    val u = dot(offset, p) / determinant
    val v = dot(direction, q) / determinant
    if (distance < 0f || u !in 0f..1f || v !in 0f..1f) return OUTSIDE

    return Vector2F(minOf(width - 1f, u * width), minOf(height - 1f, (1f - v) * height))
}

private fun cross(a: Vector3F, b: Vector3F) = Vector3F(
    a.y * b.z - a.z * b.y,
    a.z * b.x - a.x * b.z,
    a.x * b.y - a.y * b.x
)

private fun dot(a: Vector3F, b: Vector3F) = a.x * b.x + a.y * b.y + a.z * b.z
