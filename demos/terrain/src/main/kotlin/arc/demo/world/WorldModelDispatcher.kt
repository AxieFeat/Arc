package arc.demo.world

import arc.demo.world.block.Block
import arc.demo.world.block.VoxelModel
import arc.graphics.DrawBuffer
import arc.graphics.Drawer
import arc.graphics.DrawerMode
import arc.renderer.GreedySlice
import arc.renderer.VertexArena
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.model.Face
import arc.texture.TextureAtlas
import arc.util.pattern.Cleanable
import korlibs.math.geom.Matrix4

class WorldModelDispatcher(
    val world: World,
    val drawer: Drawer,
    var cubes: Array<Block?>,
    val ambientOcclusion: Boolean = true
) : Cleanable {

    private val tile = GreedySlice(16)
    private val geometry = mutableMapOf<TextureAtlas, VertexArena.Lease>()
    private val flat = FloatArray(8)
    private val factors = FloatArray(8)
    private val quad = FaceGeometry()
    val vegetation = mutableListOf<Matrix4>()
    var visibleFaces = 0
        private set
    var emittedQuads = 0
        private set
    private val aoFactor = 0.15f

    private val vertexFormat = VertexFormat.builder()
        .add(VertexFormatElement.POSITION)
        .add(VertexFormatElement.UV)
        .add(VertexFormatElement.COLOR)
        .build()

    init {
        rebuild(cubes)
    }

    fun render() {
        for ((texture, lease) in geometry) {
            texture.bind()
            drawer.draw(lease.vertices)
        }
    }

    private fun cell(face: Face, plane: Int, u: Int, v: Int): Block? {
        val index = when (face) {
            Face.UP, Face.DOWN -> plane * 256 + v * 16 + u
            Face.NORTH, Face.SOUTH -> v * 256 + plane * 16 + u
            Face.WEST, Face.EAST -> v * 256 + u * 16 + plane
        }
        return cubes[index]
    }

    private fun generate(buffer: DrawBuffer, face: Face, plane: Int, texture: TextureAtlas) {
        val (dx, dy, dz) = face.normal
        val light = when (face) {
            Face.UP -> 1.0f
            Face.DOWN -> 0.75f
            Face.NORTH -> 0.8f
            Face.SOUTH -> 0.9f
            Face.WEST -> 0.85f
            Face.EAST -> 0.95f
        }

        for (v in 0 until 16) {
            for (u in 0 until 16) {
                val block = cell(face, plane, u, v) ?: continue
                if (world.atlas(block.model) !== texture) continue
                val x = block.x
                val y = block.y
                val z = block.z
                if (isBlocked(x + dx.toInt(), y + dy.toInt(), z + dz.toInt())) continue

                val placement = block.model as? VoxelModel
                val model = placement?.geometry ?: block.model
                val offsetX = placement?.offsetX ?: 0f
                val offsetY = placement?.offsetY ?: 0f
                val offsetZ = placement?.offsetZ ?: 0f
                for (cube in model.cubes) {
                    val region = cube.faces[face] ?: continue
                    val x1 = cube.from.x + offsetX
                    val y1 = cube.from.y + offsetY
                    val z1 = cube.from.z + offsetZ
                    val x2 = cube.to.x + offsetX
                    val y2 = cube.to.y + offsetY
                    val z2 = cube.to.z + offsetZ
                    val uMin = region.uvMin.x.toFloat() / texture.width
                    val vMin = region.uvMin.y.toFloat() / texture.height
                    val uMax = region.uvMax.x.toFloat() / texture.width
                    val vMax = region.uvMax.y.toFloat() / texture.height
                    val ao = if (ambientOcclusion) calculateAO(face, x, y, z) else flat
                    visibleFaces++

                    // Repeating a whole tile is safe. Atlas regions and AO gradients need their own corners.
                    val full = model.cubes.size == 1 && x1 == x.toFloat() && y1 == y.toFloat() && z1 == z.toFloat() &&
                            x2 == x + 1f && y2 == y + 1f && z2 == z + 1f
                    val repeats = uMin == 0f && vMin == 0f && uMax == 1f && vMax == 1f
                    if (full && repeats && cube.lightLevel.toInt() == 0 && ao.all { it == 0f }) {
                        tile[u, v] = 1
                        if (face == Face.UP && (x * 37 + z * 17) and 7 == 0) {
                            vegetation.add(Matrix4.IDENTITY.translated(x + 0.5f, y2, z + 0.5f))
                        }
                    } else {
                        val vertices = quad.vertices(face, x1, y1, z1, x2, y2, z2, ao, light)
                        val emission = if (cube.lightLevel > 0) cube.lightColor else null
                        emittedQuads++
                        quad.addQuad(buffer, uMin, vMin, uMax, vMax, vertices, emission)
                    }
                }
            }
        }

        drawMerged(buffer, face, plane, light)
    }

    private fun drawMerged(buffer: DrawBuffer, face: Face, plane: Int, light: Float) {
        tile.drain { u, v, width, height, _ ->
            val start = checkNotNull(cell(face, plane, u, v))
            val end = checkNotNull(cell(face, plane, u + width - 1, v + height - 1))
            val vertices = quad.vertices(
                face, start.x.toFloat(), start.y.toFloat(), start.z.toFloat(),
                end.x + 1f, end.y + 1f, end.z + 1f, flat, light
            )
            emittedQuads++
            quad.addQuad(buffer, 0f, 0f, width.toFloat(), height.toFloat(), vertices)
        }
    }

    private fun calculateAO(face: Face, x: Int, y: Int, z: Int): FloatArray {
        val offsets = face.occlusionOffsets()
        for (i in factors.indices) {
            factors[i] = if (isBlocked(x + offsets[i][0], y + offsets[i][1], z + offsets[i][2])) aoFactor else 0f
        }

        return factors
    }

    private fun isBlocked(x: Int, y: Int, z: Int): Boolean {
        return world.getChunk(x shr 4, z shr 4)?.takeIf { it.isLoaded }?.getBlock(x and 15, y, z and 15) != null
    }

    fun rebuild(cubes: Array<Block?>) {
        this.cubes = cubes

        visibleFaces = 0
        emittedQuads = 0
        vegetation.clear()
        val faces = mutableMapOf<TextureAtlas, Int>()
        for (block in cubes) {
            if (block == null) continue
            val atlas = world.atlas(block.model)
            val geometry = (block.model as? VoxelModel)?.geometry ?: block.model
            faces[atlas] = faces.getOrElse(atlas) { 0 } + geometry.cubes.sumOf { it.faces.size }
        }
        for (removed in geometry.keys - faces.keys) {
            geometry.remove(removed)?.close()
        }

        for ((texture, count) in faces) {
            val words = count * 6 * vertexFormat.nextOffset / Int.SIZE_BYTES
            drawer.begin(DrawerMode.TRIANGLES, vertexFormat, maxOf(1, words)).use { buffer ->
                for (face in Face.entries) {
                    for (plane in 0 until 16) {
                        generate(buffer, face, plane, texture)
                    }
                }
                val next = world.arena.upload(buffer, geometry[texture])
                if (next == null) geometry.remove(texture) else geometry[texture] = next
            }
        }
    }

    override fun cleanup() {
        geometry.values.forEach { it.close() }
        geometry.clear()
        vegetation.clear()
    }
}
