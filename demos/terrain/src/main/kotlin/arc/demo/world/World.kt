package arc.demo.world

import arc.demo.VoxelGame
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.cos
import arc.demo.entity.Player
import arc.demo.world.block.Block
import arc.demo.world.chunk.Chunk
import arc.model.Model
import arc.graphics.DrawerMode
import arc.graphics.SamplerDescription
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.renderer.ForwardRenderer
import arc.renderer.Material
import arc.renderer.VertexArena
import arc.shader.ShaderInstance
import arc.texture.TextureAtlas
import arc.util.Color

class World : AutoCloseable {

    private val context = VoxelGame.application.renderContext
    internal val arena = VertexArena(context.device)
    private val repeat = context.device.createSampler(SamplerDescription(repeat = true))
    private val textures = mutableMapOf<String, TextureAtlas>()
    private val grass = Material.unlit(tint = Color.of(23, 90, 77))
    private val renderer = ForwardRenderer(context, VoxelGame.application.backend.name == "opengles")
    private val blades = context.drawer.begin(
        DrawerMode.TRIANGLES, VertexFormat.builder().add(VertexFormatElement.POSITION).build()
    ).use {
        repeat(3) { tier ->
            val y = tier * 0.75f
            val radius = 0.92f - tier * 0.18f
            repeat(7) { side ->
                val a = side * 0.897598f
                val b = (side + 1) * 0.897598f
                it.addVertex(cos(a) * radius, y, -sin(a) * radius)
                it.addVertex(cos(b) * radius, y, -sin(b) * radius)
                it.addVertex(0f, y + 1.65f, 0f)
            }
        }

        it.buildArray()
    }
    private val plants = Mesh(blades)
    private val visible = mutableListOf<WorldModelDispatcher>()
    private val chunks = Long2ObjectOpenHashMap<Chunk>()
    internal val generator = TerrainGenerator()

    internal fun atlas(model: Model): TextureAtlas {
        return textures.getOrPut(model.texture.base64Image) { model.texture.toAtlasTexture() }
    }

    override fun close() {
        chunks.values.forEach { chunk -> chunk.sections.forEach { it?.unload() } }
        textures.values.forEach { it.cleanup() }
        repeat.cleanup()
        renderer.close()
        grass.close()
        blades.cleanup()
        arena.close()
    }

    fun getChunk(chunkX: Int, chunkZ: Int): Chunk? {
        return chunks[key(chunkX, chunkZ)]
    }

    fun getOrCreateChunk(chunkX: Int, chunkZ: Int): Chunk {
        val index = key(chunkX, chunkZ)
        return chunks[index] ?: Chunk(this, chunkX, chunkZ).also { chunks.put(index, it) }
    }

    fun getBlock(x: Int, y: Int, z: Int): Block? {
        val chunkX = x shr 4
        val chunkZ = z shr 4
        val chunk = getChunk(chunkX, chunkZ) ?: return null
        return chunk.getBlock(x and 15, y, z and 15)
    }

    fun setBlock(x: Int, y: Int, z: Int, model: Model?) {
        if (y !in 0..255) return

        val chunkX = x shr 4
        val chunkZ = z shr 4
        val chunk = getOrCreateChunk(chunkX, chunkZ)
        chunk.setBlock(x and 15, y, z and 15, model)
    }

    fun setBlockAndUpdateChunk(x: Int, y: Int, z: Int, model: Model? = generator.model()) {
        if (y !in 0..255) return

        val chunkX = x shr 4
        val chunkZ = z shr 4
        val chunk = getOrCreateChunk(chunkX, chunkZ)
        chunk.setBlockAndUpdateChunk(x and 15, y, z and 15, model)
    }

    fun updateChunkSection(chunkX: Int, chunkY: Int, chunkZ: Int) {
        getChunk(chunkX, chunkZ)?.getSection(chunkY)?.rebuildModel()
    }

    fun render(shader: ShaderInstance, player: Player) {
        shader.bind()

        loadNearest(player)

        val camera = checkNotNull(VoxelGame.screen).camera
        visible.clear()
        val iterator = chunks.values.iterator()
        while (iterator.hasNext()) {
            val chunk = iterator.next()
            if (!player.shouldRender(chunk)) {
                chunk.unload()
                if (player.shouldDelete(chunk)) iterator.remove()
                continue
            }
            if (!chunk.isLoaded) continue
            for (section in chunk.sections) {
                if (section != null && camera.frustum.isBoxInFrustum(section.aabb)) {
                    section.dispatcher?.let(visible::add)
                }
            }
        }

        context.beginScopedPass(setOf(0)).use {
            context.bindSampler(repeat)
            visible.forEach { it.render() }
        }
        shader.unbind()
        renderer.render(camera) {
            for (section in visible) {
                for (model in section.vegetation) {
                    draw(plants, grass, model)
                }
            }
        }
    }

    private fun loadNearest(player: Player) {
        val point = player.camera.position
        val originX = floor(point.x).toInt() shr 4
        val originZ = floor(point.z).toInt() shr 4
        val radius = player.viewDistance
        var best = Float.POSITIVE_INFINITY
        var nextX = 0
        var nextZ = 0

        for (dz in -radius..radius) {
            for (dx in -radius..radius) {
                if (dx * dx + dz * dz > radius * radius) continue
                val x = originX + dx
                val z = originZ + dz
                if (getChunk(x, z)?.isLoaded == true) continue

                val px = x * 16 + 8 - point.x
                val pz = z * 16 + 8 - point.z
                val distance = px * px + pz * pz
                if (distance >= best) continue

                best = distance
                nextX = x
                nextZ = z
            }
        }

        if (best.isFinite()) generateChunkAt(nextX, nextZ).load()
    }

    internal fun generateChunkAt(x: Int, z: Int): Chunk {
        val chunk = getOrCreateChunk(x, z)
        if (chunk.isEmpty()) generator.populate(chunk)

        return chunk
    }

    private fun key(x: Int, z: Int) = (x.toLong() shl Int.SIZE_BITS) or z.toUInt().toLong()
}
