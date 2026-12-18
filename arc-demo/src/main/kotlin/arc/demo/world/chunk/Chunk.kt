package arc.demo.world.chunk

import arc.demo.world.World
import arc.demo.world.block.Block
import arc.model.Model

class Chunk(
    val world: World,
    val x: Int,
    val z: Int
) {

    var sections = Array<ChunkSection?>(16) { null }
    var isLoaded = false
        private set

    fun getSection(y: Int): ChunkSection? {
        return if (y in 0 until 16) sections[y] else null
    }

    fun getOrCreateSection(y: Int): ChunkSection {
        return sections[y] ?: ChunkSection(this).also { sections[y] = it }
    }

    fun getBlock(x: Int, y: Int, z: Int): Block? {
        val sectionIndex = y shr 4
        return getSection(sectionIndex)?.getBlock(x and 15, y and 15, z and 15)
    }

    fun setBlockAndUpdateChunk(x: Int, y: Int, z: Int, model: Model?) {
        val sectionIndex = y shr 4
        val section = getOrCreateSection(sectionIndex)
        section.setBlock(x and 15, y and 15, z and 15, model)
        if (isLoaded && !section.isLoaded) section.load() else section.rebuildModel()

        // Ambient occlusion also samples diagonally adjacent sections.
        for (dx in ((x - 1) shr 4)..((x + 1) shr 4)) {
            for (dz in ((z - 1) shr 4)..((z + 1) shr 4)) {
                for (sy in ((y - 1) shr 4)..((y + 1) shr 4)) {
                    if (dx != 0 || dz != 0 || sy != sectionIndex) world.updateChunkSection(this.x + dx, sy, this.z + dz)
                }
            }
        }
    }

    fun setBlock(x: Int, y: Int, z: Int, model: Model?): ChunkSection {
        val sectionIndex = y shr 4
        val section = getOrCreateSection(sectionIndex)
        section.setBlock(x and 15, y and 15, z and 15, model)

        return section
    }

    fun unload() {
        if (!isLoaded) return
        isLoaded = false
        sections.forEach { it?.unload() }
        refreshNeighbours()
    }

    fun load() {
        if (isLoaded) return
        isLoaded = true
        sections.forEach { it?.load() }
        refreshNeighbours()
    }

    private fun refreshNeighbours() {
        for (dx in -1..1) {
            for (dz in -1..1) {
                if (dx == 0 && dz == 0) continue
                val neighbour = world.getChunk(x + dx, z + dz) ?: continue
                if (!neighbour.isLoaded) continue
                val dirty = BooleanArray(sections.size)
                for ((sy, section) in sections.withIndex()) {
                    if (section == null) continue
                    for (block in section.blocks) {
                        if (block == null) continue
                        if (dx != 0 && block.x and 15 != (if (dx < 0) 0 else 15)) continue
                        if (dz != 0 && block.z and 15 != (if (dz < 0) 0 else 15)) continue
                        dirty[sy] = true
                        if (sy > 0 && block.y and 15 == 0) dirty[sy - 1] = true
                        if (sy < dirty.lastIndex && block.y and 15 == 15) dirty[sy + 1] = true
                    }
                }
                dirty.forEachIndexed { index, changed -> if (changed) neighbour.getSection(index)?.rebuildModel() }
            }
        }
    }

    fun isEmpty(): Boolean {
        return sections.filterNotNull().isEmpty()
    }
}
