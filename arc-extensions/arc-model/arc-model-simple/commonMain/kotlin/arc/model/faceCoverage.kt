package arc.model

import arc.model.cube.Cube
import korlibs.math.geom.Vector3F
import kotlin.math.abs

internal const val FACE_EPSILON = 0.001f

internal fun hasNearFace(cube: Cube, face: Face, candidates: List<Cube>): Boolean {
    if (cube.rotation.lengthSquared != 0f) return false
    val sourceFrom = cube.from
    val sourceTo = cube.to
    val plane = face.plane(sourceFrom, sourceTo)
    val opposite = face.opposingFace()
    for (other in candidates) {
        if (other === cube || other.rotation.lengthSquared != 0f) continue
        val from = other.from
        val to = other.to
        if (abs(plane - opposite.plane(from, to)) <= FACE_EPSILON && face.coveredBy(sourceFrom, sourceTo, from, to)) return true
    }
    return false
}

internal fun Face.plane(from: Vector3F, to: Vector3F) = when (this) {
    Face.NORTH -> from.z
    Face.SOUTH -> to.z
    Face.WEST -> from.x
    Face.EAST -> to.x
    Face.DOWN -> from.y
    Face.UP -> to.y
}

internal fun Face.opposingFace() = when (this) {
    Face.NORTH -> Face.SOUTH
    Face.SOUTH -> Face.NORTH
    Face.WEST -> Face.EAST
    Face.EAST -> Face.WEST
    Face.DOWN -> Face.UP
    Face.UP -> Face.DOWN
}

internal fun Face.coveredBy(sourceFrom: Vector3F, sourceTo: Vector3F, from: Vector3F, to: Vector3F) = when (this) {
    Face.NORTH, Face.SOUTH -> {
        coveredRange(sourceFrom.x, sourceTo.x, from.x, to.x) && coveredRange(sourceFrom.y, sourceTo.y, from.y, to.y)
    }
    Face.EAST, Face.WEST -> {
        coveredRange(sourceFrom.y, sourceTo.y, from.y, to.y) && coveredRange(sourceFrom.z, sourceTo.z, from.z, to.z)
    }
    Face.UP, Face.DOWN -> {
        coveredRange(sourceFrom.x, sourceTo.x, from.x, to.x) && coveredRange(sourceFrom.z, sourceTo.z, from.z, to.z)
    }
}

private fun coveredRange(sourceMin: Float, sourceMax: Float, min: Float, max: Float) =
    sourceMin >= min - FACE_EPSILON && sourceMax <= max + FACE_EPSILON
