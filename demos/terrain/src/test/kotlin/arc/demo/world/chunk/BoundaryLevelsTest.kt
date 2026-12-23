package arc.demo.world.chunk

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class BoundaryLevelsTest {

    @Test
    fun agreesWithFullSectionScan() {
        val random = Random(23)
        val marker = Any()
        for (count in listOf(0, 1, 8, 64, 256, 4096)) {
            repeat(20) {
                val blocks = arrayOfNulls<Any>(4096)
                repeat(count) { blocks[random.nextInt(blocks.size)] = marker }
                for (dx in -1..1) {
                    for (dz in -1..1) {
                        if (dx == 0 && dz == 0) continue
                        assertEquals(fullScan(blocks, dx, dz), boundaryLevels(blocks, dx, dz))
                    }
                }
            }
        }
    }

    @Test
    fun detectsExactSharedCorner() {
        val blocks = arrayOfNulls<Any>(4096)
        blocks[(15 shl 8) or (15 shl 4) or 15] = Any()
        blocks[0] = Any()
        assertEquals(BOUNDARY_PRESENT or BOUNDARY_ABOVE, boundaryLevels(blocks, 1, 1))
        assertEquals(BOUNDARY_PRESENT or BOUNDARY_BELOW, boundaryLevels(blocks, -1, -1))
        assertEquals(0, boundaryLevels(blocks, 1, -1))
    }

    private fun fullScan(blocks: Array<*>, dx: Int, dz: Int): Int {
        var levels = 0
        for (index in blocks.indices) {
            if (blocks[index] != null) {
                val x = index and 15
                val z = index shr 4 and 15
                val y = index shr 8
                val matchesX = dx == 0 || x == if (dx < 0) 0 else 15
                val matchesZ = dz == 0 || z == if (dz < 0) 0 else 15
                if (matchesX && matchesZ) {
                    levels = levels or BOUNDARY_PRESENT
                    if (y == 0) levels = levels or BOUNDARY_BELOW
                    if (y == 15) levels = levels or BOUNDARY_ABOVE
                }
            }
        }
        return levels
    }
}
