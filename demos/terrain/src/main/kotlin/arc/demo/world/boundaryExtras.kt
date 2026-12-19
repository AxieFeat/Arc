package arc.demo.world

import arc.demo.world.chunk.Chunk

internal fun World.verifyBoundary() {
    val west = generateChunkAt(0, 0)
    val east = generateChunkAt(1, 0)
    west.setBlock(15, 12, 6, generator.model())
    east.setBlock(0, 12, 6, generator.model())
    west.load()

    val exposed = faces(west)
    east.load()
    val left = faces(west)
    val right = faces(east)
    check(left < exposed)
    val start = System.nanoTime()
    setBlockAndUpdateChunk(15, 12, 6, null)
    check(faces(west) == left - 5 && faces(east) == right + 1)
    setBlockAndUpdateChunk(15, 12, 6)
    check(faces(west) == left && faces(east) == right)
    val elapsed = System.nanoTime() - start
    east.unload()
    check(faces(west) == exposed)
    east.load()
    val quads = listOf(west, east).sumOf { checkNotNull(it.getSection(0)?.dispatcher).emittedQuads }
    check(quads < left + right)
    println("S20 boundary faces=${left + right} triangles=${2 * quads} editNs=$elapsed bytes=${arena.allocatedBytes}")
}

private fun faces(chunk: Chunk) = checkNotNull(chunk.getSection(0)?.dispatcher).visibleFaces
