package arc.demo.world.chunk

import kotlin.random.Random

private fun baseline(blocks: Array<*>, dx: Int, dz: Int): Int {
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

private fun scan(sections: List<Array<*>>, method: (Array<*>, Int, Int) -> Int): Int {
    var sum = 0
    for (blocks in sections) {
        for (dx in -1..1) {
            for (dz in -1..1) {
                if (dx != 0 || dz != 0) sum += method(blocks, dx, dz)
            }
        }
    }
    return sum
}

@Suppress("MagicNumber") // Fixed benchmark occupancy and iteration counts.
fun main() {
    val random = Random(23)
    val marker = Any()
    val sections = List(128) { section ->
        arrayOfNulls<Any>(4096).also { blocks ->
            repeat((section % 8) * 64) { blocks[random.nextInt(blocks.size)] = marker }
        }
    }
    val expected = scan(sections, ::baseline)
    check(expected == scan(sections, ::boundaryLevels))
    repeat(80) { scan(sections, ::baseline); scan(sections, ::boundaryLevels) }
    repeat(5) {
        var sum = 0
        val start = System.nanoTime()
        repeat(30) { sum += scan(sections, ::baseline) }
        val baselineTime = (System.nanoTime() - start) / 30
        val optimizedStart = System.nanoTime()
        repeat(30) { sum += scan(sections, ::boundaryLevels) }
        val optimizedTime = (System.nanoTime() - optimizedStart) / 30
        check(sum == expected * 60)
        println("maskSum=$expected baselineNs=$baselineTime optimizedNs=$optimizedTime")
    }
}
