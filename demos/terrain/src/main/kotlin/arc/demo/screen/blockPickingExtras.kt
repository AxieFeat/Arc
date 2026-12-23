package arc.demo.screen

import arc.model.Face
import korlibs.math.geom.Vector3F
import kotlin.math.abs
import kotlin.math.floor

// The traversal starts in the cell containing the origin, including positions below zero.
internal inline fun pickBlock(
    origin: Vector3F,
    direction: Vector3F,
    maxDistance: Float,
    solid: (Int, Int, Int) -> Boolean
): RaycastHit? {
    require(maxDistance.isFinite() && maxDistance >= 0f)
    if (direction.lengthSquared == 0f) return null

    var x = floor(origin.x).toInt()
    var y = floor(origin.y).toInt()
    var z = floor(origin.z).toInt()

    val stepX = if (direction.x < 0) -1 else 1
    val stepY = if (direction.y < 0) -1 else 1
    val stepZ = if (direction.z < 0) -1 else 1

    val tDeltaX = if (direction.x != 0f) abs(1f / direction.x) else Float.POSITIVE_INFINITY
    val tDeltaY = if (direction.y != 0f) abs(1f / direction.y) else Float.POSITIVE_INFINITY
    val tDeltaZ = if (direction.z != 0f) abs(1f / direction.z) else Float.POSITIVE_INFINITY

    var tMaxX = if (direction.x < 0) (origin.x - x) * tDeltaX else (x + 1 - origin.x) * tDeltaX
    var tMaxY = if (direction.y < 0) (origin.y - y) * tDeltaY else (y + 1 - origin.y) * tDeltaY
    var tMaxZ = if (direction.z < 0) (origin.z - z) * tDeltaZ else (z + 1 - origin.z) * tDeltaZ

    var distanceTraveled = 0f

    var lastStepFace: Face = Face.UP

    while (distanceTraveled <= maxDistance) {
        if (solid(x, y, z)) {
            return RaycastHit(x, y, z, lastStepFace)
        }

        if (tMaxX < tMaxY && tMaxX < tMaxZ) {
            x += stepX
            distanceTraveled = tMaxX
            tMaxX += tDeltaX
            lastStepFace = if (stepX > 0) Face.WEST else Face.EAST
        } else if (tMaxY < tMaxZ) {
            y += stepY
            distanceTraveled = tMaxY
            tMaxY += tDeltaY
            lastStepFace = if (stepY > 0) Face.DOWN else Face.UP
        } else {
            z += stepZ
            distanceTraveled = tMaxZ
            tMaxZ += tDeltaZ
            lastStepFace = if (stepZ > 0) Face.NORTH else Face.SOUTH
        }
    }

    return null
}
