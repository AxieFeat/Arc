package arc.demo.world

import arc.demo.world.block.Block
import arc.graphics.DrawBuffer
import arc.graphics.Drawer
import arc.graphics.DrawerMode
import arc.renderer.GreedySlice
import arc.renderer.VertexArena
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.model.Face
import arc.texture.TextureAtlas
import arc.util.Color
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
    private val offsets = Face.entries.associateWith(::faceAOOffsets)
    private val flat = FloatArray(8)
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

                for (cube in block.model.cubes) {
                    val region = cube.faces[face] ?: continue
                    val (x1, y1, z1) = cube.from
                    val (x2, y2, z2) = cube.to
                    val uMin = region.uvMin.x.toFloat() / texture.width
                    val vMin = region.uvMin.y.toFloat() / texture.height
                    val uMax = region.uvMax.x.toFloat() / texture.width
                    val vMax = region.uvMax.y.toFloat() / texture.height
                    val ao = if (ambientOcclusion) calculateAO(face, x, y, z) else flat
                    visibleFaces++

                    // Repeating a whole tile is safe. Atlas regions and AO gradients need their own corners.
                    val full = block.model.cubes.size == 1 && x1 == x.toFloat() && y1 == y.toFloat() && z1 == z.toFloat() &&
                            x2 == x + 1f && y2 == y + 1f && z2 == z + 1f
                    val repeats = uMin == 0f && vMin == 0f && uMax == 1f && vMax == 1f
                    if (full && repeats && cube.lightLevel.toInt() == 0 && ao.all { it == 0f }) {
                        tile[u, v] = 1
                        if (face == Face.UP && (x * 37 + z * 17) and 7 == 0) {
                            vegetation.add(Matrix4.IDENTITY.translated(x + 0.5f, y2, z + 0.5f))
                        }
                    } else {
                        val vertices = getFaceVertices(face, x1, y1, z1, x2, y2, z2, ao, light)
                        val emission = if (cube.lightLevel > 0) cube.lightColor else null
                        addQuad(buffer, uMin, vMin, uMax, vMax, vertices, emission)
                    }
                }
            }
        }

        tile.drain { u, v, width, height, _ ->
            val start = checkNotNull(cell(face, plane, u, v))
            val end = checkNotNull(cell(face, plane, u + width - 1, v + height - 1))
            val vertices = getFaceVertices(
                face, start.x.toFloat(), start.y.toFloat(), start.z.toFloat(),
                end.x + 1f, end.y + 1f, end.z + 1f, flat, light
            )
            addQuad(buffer, 0f, 0f, width.toFloat(), height.toFloat(), vertices)
        }
    }

    private fun calculateAO(face: Face, x: Int, y: Int, z: Int): FloatArray {
        val offsets = offsets.getValue(face)
        return FloatArray(8) { i ->
            if (isBlocked(x + offsets[i][0], y + offsets[i][1], z + offsets[i][2])) aoFactor else 0f
        }
    }

    private fun getFaceVertices(
        face: Face,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        ao: FloatArray,
        light: Float
    ): Array<FloatArray> = when (face) {
        Face.UP -> arrayOf(
            floatArrayOf(x1, y2, z1, light * (1f - ao[2] - ao[3] - ao[4])),
            floatArrayOf(x1, y2, z2, light * (1f - ao[2] - ao[1] - ao[5])),
            floatArrayOf(x2, y2, z2, light * (1f - ao[0] - ao[1] - ao[6])),
            floatArrayOf(x2, y2, z1, light * (1f - ao[0] - ao[3] - ao[7]))
        )
        Face.DOWN -> arrayOf(
            floatArrayOf(x1, y1, z2, light * (1f - ao[2] - ao[1] - ao[5])),
            floatArrayOf(x1, y1, z1, light * (1f - ao[2] - ao[3] - ao[4])),
            floatArrayOf(x2, y1, z1, light * (1f - ao[0] - ao[3] - ao[7])),
            floatArrayOf(x2, y1, z2, light * (1f - ao[0] - ao[1] - ao[6]))
        )
        Face.NORTH -> arrayOf(
            floatArrayOf(x1, y1, z1, light * (1f - ao[2] - ao[3] - ao[4])),
            floatArrayOf(x1, y2, z1, light * (1f - ao[0] - ao[3] - ao[7])),
            floatArrayOf(x2, y2, z1, light * (1f - ao[0] - ao[1] - ao[6])),
            floatArrayOf(x2, y1, z1, light * (1f - ao[2] - ao[1] - ao[5]))
        )
        Face.SOUTH -> arrayOf(
            floatArrayOf(x2, y1, z2, light * (1f - ao[2] - ao[1] - ao[5])),
            floatArrayOf(x2, y2, z2, light * (1f - ao[0] - ao[1] - ao[6])),
            floatArrayOf(x1, y2, z2, light * (1f - ao[0] - ao[3] - ao[7])),
            floatArrayOf(x1, y1, z2, light * (1f - ao[2] - ao[3] - ao[4]))
        )
        Face.WEST -> arrayOf(
            floatArrayOf(x1, y1, z2, light * (1f - ao[1] - ao[2] - ao[5])),
            floatArrayOf(x1, y2, z2, light * (1f - ao[0] - ao[1] - ao[6])),
            floatArrayOf(x1, y2, z1, light * (1f - ao[0] - ao[3] - ao[7])),
            floatArrayOf(x1, y1, z1, light * (1f - ao[2] - ao[3] - ao[4]))
        )
        Face.EAST -> arrayOf(
            floatArrayOf(x2, y1, z1, light * (1f - ao[2] - ao[3] - ao[4])),
            floatArrayOf(x2, y2, z1, light * (1f - ao[0] - ao[3] - ao[7])),
            floatArrayOf(x2, y2, z2, light * (1f - ao[0] - ao[1] - ao[6])),
            floatArrayOf(x2, y1, z2, light * (1f - ao[2] - ao[1] - ao[5]))
        )
    }

    private fun addQuad(
        buffer: DrawBuffer,
        uMin: Float, vMin: Float, uMax: Float, vMax: Float,
        vertices: Array<FloatArray>,
        emission: Color? = null
    ) {
        emittedQuads++
        fun toColorValue(v: Float) = (v.coerceIn(0f, 1f) * 255).toInt()

        fun addVertex(x: Float, y: Float, z: Float, u: Float, v: Float, light: Float) {
            val intensity = toColorValue(light)
            buffer.addVertex(x, y, z)
                .setTexture(u, v)
                .setColor(
                    maxOf(intensity, emission?.red ?: 0),
                    maxOf(intensity, emission?.green ?: 0),
                    maxOf(intensity, emission?.blue ?: 0),
                    255
                )
        }

        addVertex(vertices[0][0], vertices[0][1], vertices[0][2], uMin, vMax, vertices[0][3])
        addVertex(vertices[1][0], vertices[1][1], vertices[1][2], uMin, vMin, vertices[1][3])
        addVertex(vertices[2][0], vertices[2][1], vertices[2][2], uMax, vMin, vertices[2][3])
        addVertex(vertices[2][0], vertices[2][1], vertices[2][2], uMax, vMin, vertices[2][3])
        addVertex(vertices[3][0], vertices[3][1], vertices[3][2], uMax, vMax, vertices[3][3])
        addVertex(vertices[0][0], vertices[0][1], vertices[0][2], uMin, vMax, vertices[0][3])
    }

    private fun isBlocked(x: Int, y: Int, z: Int): Boolean {
        return world.getChunk(x shr 4, z shr 4)?.takeIf { it.isLoaded }?.getBlock(x and 15, y, z and 15) != null
    }

    private fun faceAOOffsets(face: Face): Array<IntArray> = when (face) {
        Face.UP, Face.DOWN -> arrayOf(
            intArrayOf(1, face.normal.y.toInt(), 0), intArrayOf(0, face.normal.y.toInt(), 1), intArrayOf(-1, face.normal.y.toInt(), 0), intArrayOf(0, face.normal.y.toInt(), -1),
            intArrayOf(-1, face.normal.y.toInt(), -1), intArrayOf(-1, face.normal.y.toInt(), 1), intArrayOf(1, face.normal.y.toInt(), 1), intArrayOf(1, face.normal.y.toInt(), -1)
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

    fun rebuild(cubes: Array<Block?>) {
        this.cubes = cubes

        visibleFaces = 0
        emittedQuads = 0
        vegetation.clear()
        val faces = mutableMapOf<TextureAtlas, Int>()
        for (block in cubes) {
            if (block == null) continue
            val atlas = world.atlas(block.model)
            faces[atlas] = faces.getOrElse(atlas) { 0 } + block.model.cubes.sumOf { it.faces.size }
        }
        for (removed in geometry.keys - faces.keys) geometry.remove(removed)?.close()

        for ((texture, count) in faces) {
            val words = count * 6 * vertexFormat.nextOffset / Int.SIZE_BYTES
            drawer.begin(DrawerMode.TRIANGLES, vertexFormat, maxOf(1, words)).use { buffer ->
                for (face in Face.entries) {
                    for (plane in 0 until 16) generate(buffer, face, plane, texture)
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
