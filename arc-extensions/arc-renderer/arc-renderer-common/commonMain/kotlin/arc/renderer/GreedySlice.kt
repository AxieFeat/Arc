package arc.renderer

/**
 * Merge adjacent, equally shaded tiles of one plane. Zero denotes an empty cell.
 * Bake texture region, orientation and lighting into the key. Give discontinuous tiles
 * distinct keys to keep their internal vertices.
 */
class GreedySlice(val side: Int) {

    private val cells: IntArray

    init {
        require(side > 0 && side <= Int.MAX_VALUE / side)
        cells = IntArray(side * side)
    }

    operator fun set(u: Int, v: Int, key: Int) {
        require(u in 0 until side && v in 0 until side)
        cells[u + side * v] = key
    }

    fun drain(emit: (u: Int, v: Int, width: Int, height: Int, key: Int) -> Unit) {
        for (start in cells.indices) {
            val key = cells[start]
            if (key == 0) continue
            val u = start % side
            val v = start / side
            var width = 1
            while (u + width < side && cells[start + width] == key) {
                width++
            }
            var height = 1
            rows@ while (v + height < side) {
                val row = start + height * side
                for (i in 0 until width) {
                    if (cells[row + i] != key) break@rows
                }
                height++
            }

            for (j in 0 until height) {
                val row = start + j * side
                cells.fill(0, row, row + width)
            }
            emit(u, v, width, height, key)
        }
    }
}
