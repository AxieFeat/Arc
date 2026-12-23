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
                var dirty = 0
                for ((sy, section) in sections.withIndex()) {
                    if (section == null) continue
                    val levels = boundaryLevels(section.blocks, dx, dz)
                    if (levels and BOUNDARY_PRESENT == 0) continue
                    dirty = dirty or (1 shl sy)
                    if (sy > 0 && levels and BOUNDARY_BELOW != 0) dirty = dirty or (1 shl (sy - 1))
                    if (sy < sections.lastIndex && levels and BOUNDARY_ABOVE != 0) dirty = dirty or (1 shl (sy + 1))
                }
                while (dirty != 0) {
                    val index = dirty.countTrailingZeroBits()
                    dirty = dirty and (dirty - 1)
                    neighbour.getSection(index)?.rebuildModel()
                }
            }
        }
    }

    fun isEmpty(): Boolean {
        return sections.all { it == null }
    }
}
