package arc.input.mouse

import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector2F
import korlibs.math.geom.Vector3F

internal const val PLANE_WIDTH = 20f
internal const val PLANE_HEIGHT = 10f
internal val OUTSIDE = Vector2F(-1f, -1f)
private const val PARALLEL_EPSILON_SQUARED = 1e-12

// Intersect the two affine-transformed edges in world space, including reflections and shear.
// Promote input components before subtraction/multiplication: even valid float scales and ray
// directions routinely overflow or underflow a float product of three squared lengths.
internal fun displayPoint(matrix: Matrix4, origin: Vector3F, direction: Vector3F, width: Int, height: Int): Vector2F {
    if (width <= 0 || height <= 0) return OUTSIDE

    val edgeXX = matrix.v00.toDouble() * PLANE_WIDTH
    val edgeXY = matrix.v10.toDouble() * PLANE_WIDTH
    val edgeXZ = matrix.v20.toDouble() * PLANE_WIDTH
    val edgeYX = matrix.v01.toDouble() * PLANE_HEIGHT
    val edgeYY = matrix.v11.toDouble() * PLANE_HEIGHT
    val edgeYZ = matrix.v21.toDouble() * PLANE_HEIGHT
    val rayX = direction.x.toDouble()
    val rayY = direction.y.toDouble()
    val rayZ = direction.z.toDouble()

    val perpendicularX = rayY * edgeYZ - rayZ * edgeYY
    val perpendicularY = rayZ * edgeYX - rayX * edgeYZ
    val perpendicularZ = rayX * edgeYY - rayY * edgeYX
    val determinant = edgeXX * perpendicularX + edgeXY * perpendicularY + edgeXZ * perpendicularZ
    val scaleSquared = squaredLength(edgeXX, edgeXY, edgeXZ) * squaredLength(edgeYX, edgeYY, edgeYZ) * squaredLength(rayX, rayY, rayZ)
    if (!scaleSquared.isFinite() || determinant * determinant <= PARALLEL_EPSILON_SQUARED * scaleSquared) return OUTSIDE

    val offsetX = origin.x.toDouble() - matrix.v03
    val offsetY = origin.y.toDouble() - matrix.v13
    val offsetZ = origin.z.toDouble() - matrix.v23
    val crossX = offsetY * edgeXZ - offsetZ * edgeXY
    val crossY = offsetZ * edgeXX - offsetX * edgeXZ
    val crossZ = offsetX * edgeXY - offsetY * edgeXX
    val distance = (edgeYX * crossX + edgeYY * crossY + edgeYZ * crossZ) / determinant
    val horizontal = (offsetX * perpendicularX + offsetY * perpendicularY + offsetZ * perpendicularZ) / determinant
    val vertical = (rayX * crossX + rayY * crossY + rayZ * crossZ) / determinant
    if (!distance.isFinite() || distance < 0.0) return OUTSIDE
    if (horizontal !in 0.0..1.0 || vertical !in 0.0..1.0) return OUTSIDE

    return Vector2F(minOf(width - 1.0, horizontal * width).toFloat(), minOf(height - 1.0, (1.0 - vertical) * height).toFloat())
}

private fun squaredLength(x: Double, y: Double, z: Double): Double = x * x + y * y + z * z
