package arc.demo.world

import arc.demo.VoxelGame
import arc.demo.entity.Player
import arc.demo.world.block.Block
import arc.demo.world.chunk.Chunk
import arc.model.Face
import arc.model.Model
import arc.model.cube.Cube
import arc.model.cube.CubeFace
import arc.model.texture.ModelTexture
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
import de.articdive.jnoise.core.api.functions.Interpolation
import de.articdive.jnoise.generators.noisegen.perlin.PerlinNoiseGenerator
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors

class World : AutoCloseable {

    private val context = VoxelGame.application.renderContext
    internal val arena = VertexArena(context.device)
    private val repeat = context.device.createSampler(SamplerDescription(repeat = true))
    private val textures = mutableMapOf<String, TextureAtlas>()
    private val grass = Material.unlit(tint = Color.of(56, 149, 49))
    private val renderer = ForwardRenderer(context, VoxelGame.application.backend.name == "opengles")
    private val blades = context.drawer.begin(
        DrawerMode.TRIANGLES, VertexFormat.builder().add(VertexFormatElement.POSITION).build()
    ).use {
        it.addVertex(-0.2f, 0f, 0f).addVertex(0.2f, 0f, 0f).addVertex(0.05f, 0.6f, 0f)
        it.addVertex(0f, 0f, -0.2f).addVertex(0f, 0f, 0.2f).addVertex(0f, 0.5f, 0.05f)
        it.buildArray()
    }
    private val plants = Mesh(blades)
    private val visible = mutableListOf<WorldModelDispatcher>()

    internal fun atlas(model: Model): TextureAtlas {
        return textures.getOrPut(model.texture.base64Image) { model.texture.toAtlasTexture() }
    }

    override fun close() {
        executor.shutdown()
        chunks.values.forEach { chunk -> chunk.sections.forEach { it?.unload() } }
        textures.values.forEach { it.cleanup() }
        repeat.cleanup()
        renderer.close()
        grass.close()
        blades.cleanup()
        arena.close()
    }

    private val executor = Executors.newFixedThreadPool(4)

    private val noise = PerlinNoiseGenerator.newBuilder().setInterpolation(Interpolation.COSINE).build();
    val chunks = mutableMapOf<Pair<Int, Int>, Chunk>()

    fun getChunk(chunkX: Int, chunkZ: Int): Chunk? {
        return chunks[chunkX to chunkZ]
    }

    fun getOrCreateChunk(chunkX: Int, chunkZ: Int): Chunk {
        return chunks.getOrPut(chunkX to chunkZ) { Chunk(this, chunkX, chunkZ) }
    }

    fun getBlock(x: Int, y: Int, z: Int): Block? {
        val chunkX = x shr 4
        val chunkZ = z shr 4
        val chunk = getChunk(chunkX, chunkZ) ?: return null
        return chunk.getBlock(x and 15, y, z and 15)
    }

    fun setBlock(x: Int, y: Int, z: Int, model: Model?) {
        if(y !in 0..255) {
            println("Can not block at [$y] height!")
            return
        }

        val chunkX = x shr 4
        val chunkZ = z shr 4
        val chunk = getOrCreateChunk(chunkX, chunkZ)
        chunk.setBlock(x and 15, y, z and 15, model)
    }

    fun setBlockAndUpdateChunk(x: Int, y: Int, z: Int, model: Model? = model()) {
        if(y !in 0..255) {
            println("Can not block at [$y] height!")
            return
        }

        val start = System.currentTimeMillis()
        val chunkX = x shr 4
        val chunkZ = z shr 4
        val chunk = getOrCreateChunk(chunkX, chunkZ)
        chunk.setBlockAndUpdateChunk(x and 15, y, z and 15, model)
        println("Block [$x:$y:$z] took ${System.currentTimeMillis() - start} ms")
    }

    fun updateChunkSection(chunkX: Int, chunkY: Int, chunkZ: Int) {
        getChunk(chunkX, chunkZ)?.getSection(chunkY)?.rebuildModel()
    }

    fun allChanged() {
        var counter = 0
        chunks.values.forEach { chunk ->
            chunk.sections.forEach { section ->
                section?.rebuildModel()
                counter += section?.dispatcher?.cubes?.size ?: 0
            }
        }
        println("Blocks in world: $counter")
    }

    fun render(shader: ShaderInstance, player: Player) {
        shader.bind()

        // Load the nearest missing chunk first, without blocking the first frame on the whole world.
        val next = player.shouldLoad()
            .sortedBy { (x, z) ->
                val dx = x * 16 + 8 - player.position.x
                val dz = z * 16 + 8 - player.position.z
                dx * dx + dz * dz
            }
            .firstOrNull { (x, z) -> getChunk(x, z)?.isLoaded != true }
        if (next != null) {
            val chunk = getChunk(next.first, next.second)
                ?.takeUnless { it.isEmpty() }
                ?: generateChunkAt(next.first, next.second).join()
            chunk?.load()
        }

        val camera = checkNotNull(VoxelGame.screen).camera
        visible.clear()
        for (chunk in chunks.values) {
            if (!player.shouldRender(chunk)) {
                chunk.unload()
                if (player.shouldDelete(chunk)) chunk.sections.fill(null)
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
                for (model in section.vegetation) draw(plants, grass, model)
            }
        }
    }

    fun generateChunkAt(chunkX: Int, chunkZ: Int): CompletableFuture<Chunk?> {
        if(getChunk(chunkX, chunkZ) != null && !getChunk(chunkX, chunkZ)!!.isEmpty()) return CompletableFuture.completedFuture(null)

        return CompletableFuture.supplyAsync({
            val start = System.currentTimeMillis()
            val scale = 0.05
            val maxHeight = 255

            val chunk = getOrCreateChunk(chunkX, chunkZ)

            for (localX in 0 until 16) {
                for (localZ in 0 until 16) {
                    val worldX = chunkX * 16 + localX
                    val worldZ = chunkZ * 16 + localZ

                    val height = (perlin(worldX * scale, worldZ * scale) * 10).toInt()
                        .coerceIn(1, maxHeight)

                    for (y in 0 until height) {
                        chunk.setBlock(localX, y, localZ, model())
                    }
                }
            }

            println("Chunk [${chunkX}:${chunkZ}] generated for ${System.currentTimeMillis() - start} ms!")

            chunk
        }, executor)
    }

    fun verifyBoundary() {
        val west = checkNotNull(generateChunkAt(0, 0).join())
        val east = checkNotNull(generateChunkAt(1, 0).join())
        west.setBlock(15, 12, 6, model())
        east.setBlock(0, 12, 6, model())
        west.load()

        fun faces(chunk: Chunk) = checkNotNull(chunk.getSection(0)?.dispatcher).visibleFaces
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

    fun unload(chunkX: Int, chunkZ: Int) {
        getChunk(chunkX, chunkZ)?.unload()
    }

    private fun perlin(x: Double, y: Double): Double {
        val value = noise.evaluateNoise(x, y)

        return (value + 1.0) / 2.0
//        return 0.0
    }

    private fun model() = Model.builder()
        .addCube(
            Cube.builder()
                .setFrom(0f, 0f, 0f)
                .setTo(1f, 1f, 1f)
                .addFace(Face.NORTH, defaultFace())
                .addFace(Face.SOUTH, defaultFace())
                .addFace(Face.WEST, defaultFace())
                .addFace(Face.EAST, defaultFace())
                .addFace(Face.UP, defaultFace())
                .addFace(Face.DOWN, defaultFace())
                .build()
        )
        .setTexture(
            ModelTexture.builder()
                .setImage("iVBORw0KGgoAAAANSUhEUgAAABAAAAAQCAAAAAA6mKC9AAAAZElEQVR42jWNsQ0AMQjEGJcB3HsEr/xSkncBOgkfUyXIguoo4mEXGdkFFvBdlGmpwKCAWIWOeYFladCK4n2BXZZn6vR3dsXRfLnKWfFoXmtUrX81AiboaZ9u4I1G8KdqPICl6AdyLn2NfcJFIAAAAABJRU5ErkJggg==")
                .build()
        )
        .build()

    private fun defaultFace(): CubeFace {
        return CubeFace.builder()
            .setUvMin(0, 0)
            .setUvMax(16, 16)
            .build()
    }
}
