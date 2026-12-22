package arc.demo.world.chunk

internal const val BOUNDARY_PRESENT = 1
internal const val BOUNDARY_BELOW = 2
internal const val BOUNDARY_ABOVE = 4
private const val SECTION_LAST = 15

/**
 * Finds occupied vertical levels on the face or edge shared with an adjacent column.
 * A section stores x-fastest, then z, then y. A nonzero horizontal offset selects one
 * coordinate on that axis; at least one axis is nonzero.
 */
internal fun boundaryLevels(blocks: Array<*>, dx: Int, dz: Int): Int {
    var levels = 0
    if (occupiedPlane(blocks, dx, dz, 0)) levels = BOUNDARY_PRESENT or BOUNDARY_BELOW
    if (occupiedPlane(blocks, dx, dz, SECTION_LAST)) levels = levels or BOUNDARY_PRESENT or BOUNDARY_ABOVE
    if (levels != 0) return levels

    // A single interior hit proves same-level occupancy.
    for (y in 1 until SECTION_LAST) {
        if (occupiedPlane(blocks, dx, dz, y)) return BOUNDARY_PRESENT
    }
    return 0
}

private fun occupiedPlane(blocks: Array<*>, dx: Int, dz: Int, y: Int): Boolean {
    val minX = if (dx > 0) SECTION_LAST else 0
    val maxX = if (dx < 0) 0 else SECTION_LAST
    val minZ = if (dz > 0) SECTION_LAST else 0
    val maxZ = if (dz < 0) 0 else SECTION_LAST
    for (z in minZ..maxZ) {
        for (x in minX..maxX) {
            if (blocks[(y shl 8) or (z shl 4) or x] != null) return true
        }
    }
    return false
}
