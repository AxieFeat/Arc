package arc.demo.world

import arc.model.Face

private val offsets = Face.entries.associateWith(::faceAOOffsets)

internal fun Face.occlusionOffsets(): Array<IntArray> = offsets.getValue(this)

private fun faceAOOffsets(face: Face): Array<IntArray> = when (face) {
    Face.UP, Face.DOWN -> arrayOf(
        intArrayOf(1, face.normal.y.toInt(), 0),
        intArrayOf(0, face.normal.y.toInt(), 1),
        intArrayOf(-1, face.normal.y.toInt(), 0),
        intArrayOf(0, face.normal.y.toInt(), -1),
        intArrayOf(-1, face.normal.y.toInt(), -1),
        intArrayOf(-1, face.normal.y.toInt(), 1),
        intArrayOf(1, face.normal.y.toInt(), 1),
        intArrayOf(1, face.normal.y.toInt(), -1)
    )
    Face.NORTH, Face.SOUTH -> arrayOf(
        intArrayOf(0, 1, face.z()), intArrayOf(1, 0, face.z()), intArrayOf(0, -1, face.z()), intArrayOf(-1, 0, face.z()),
        intArrayOf(-1, -1, face.z()), intArrayOf(1, -1, face.z()), intArrayOf(1, 1, face.z()), intArrayOf(-1, 1, face.z())
    )
    Face.WEST, Face.EAST -> arrayOf(
        intArrayOf(face.x(), 1, 0), intArrayOf(face.x(), 0, 1), intArrayOf(face.x(), -1, 0), intArrayOf(face.x(), 0, -1),
        intArrayOf(face.x(), -1, -1), intArrayOf(face.x(), -1, 1), intArrayOf(face.x(), 1, 1), intArrayOf(face.x(), 1, -1)
    )
}

private fun Face.x() = when (this) {
    Face.WEST -> -1
    Face.EAST -> 1
    else -> 0
}

private fun Face.z() = when (this) {
    Face.NORTH -> -1
    Face.SOUTH -> 1
    else -> 0
}
