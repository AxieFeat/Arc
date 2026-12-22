package arc.model

import arc.ArcObjectProvider
import arc.graphics.DrawBuffer
import arc.graphics.Drawer
import arc.graphics.DrawerMode
import arc.graphics.ModelHandler
import arc.graphics.RenderTarget
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshProvider
import arc.graphics.vertex.PosedMeshProvider
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.forEachPosedMesh
import arc.model.animation.AnimationChannel
import arc.model.animation.AnimationLoopMode
import arc.model.cube.CubeFace
import arc.model.cube.SimpleCube
import arc.model.cube.SimpleCubeFace
import arc.model.texture.ModelTexture
import arc.renderer.Material
import arc.renderer.RenderStats
import arc.renderer.Renderer
import arc.texture.TextureAtlas
import arc.util.Color
import arc.util.provider.register
import com.ditchoom.buffer.PlatformBuffer
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector2I
import korlibs.math.geom.Vector3F
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Model-space coordinates and byte capacities are part of these regression checks.
class ModelHandlerTest {

    private val atlas = TestAtlas()
    private val uploads = Uploads()
    private val texture = object : ModelTexture {
        override val base64Image = ""
        override fun toAtlasTexture(): TextureAtlas = atlas
    }

    @BeforeTest
    fun bootstrap() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        SimpleModelExtension.bootstrap(ArcObjectProvider)
        ArcObjectProvider.register<VertexBuffer.Factory>(uploads, true)
    }

    @Test
    fun rollsBackInvalidPlayback() {
        val built = model(texture) {
            group("arm") {
                cube { setTo(1f, 1f, 1f); faces(Face.NORTH) {} }
            }
            cube { setFrom(3f, 0f, 0f); setTo(4f, 1f, 1f); faces(Face.NORTH) {} }
            for (name in listOf("up", "down", "bad")) {
                animation(name, if (name == "bad") 0.1f else 1f, AnimationLoopMode.HOLD_ON_LAST_FRAME) {
                    track("arm") { key(AnimationChannel.POSITION, 1f, Vector3F(0f, if (name == "down") -2f else 2f, 0f)) }
                }
            }
        }
        val handler = ModelHandler.of(uploads, built)
        handler.use {
            assertEquals(2, handler.meshes.size)
            assertEquals(listOf(36, 36), uploads.words)
            assertEquals(4f, handler.aabb.max.x)
            handler.playAnimation("up")
            handler.tick(0.5f)
            val middle = handler.aabb
            assertEquals(2f, middle.max.y)
            assertEquals(0f, middle.min.y)
            assertFailsWith<IllegalArgumentException> { handler.playAnimation("bad") }
            assertFailsWith<IllegalArgumentException> { handler.tick(-1f) }
            assertSame(middle, handler.aabb)
            handler.playAnimation("down")
            handler.tick(0.5f)
            handler.stopAnimation("up")
            assertEquals(-1f, handler.aabb.min.y)
            handler.stopAnimation("down")
            assertEquals(0f, handler.aabb.min.y)
            handler.position(3f, 0f, 0f)
            handler.rotate(z = 90f)
            assertEquals(3f, handler.aabb.max.x, 0.00001f)
            assertEquals(4f, handler.aabb.max.y, 0.00001f)
        }
        handler.close()
        assertEquals(1, atlas.closed)
        assertEquals(2, uploads.closed)
        assertFailsWith<IllegalStateException> { handler.tick(0f) }
        assertFailsWith<IllegalStateException> { handler.meshes }
    }

    @Test
    fun recordsPosedMeshTransforms() {
        val figure = model(texture) {
            group("empty") { cube { setTo(1f, 1f, 1f) } }
            group("arm") { cube { setTo(1f, 1f, 1f); faces(Face.NORTH) {} } }
            cube { setFrom(3f, 0f, 0f); setTo(4f, 1f, 1f); faces(Face.NORTH) {} }
            animation("up", 1f) {
                track("arm") { key(AnimationChannel.POSITION, 1f, Vector3F(0f, 2f, 0f)) }
            }
        }
        val renderer = RecordingRenderer()
        val parent = Matrix4.IDENTITY.scaled(2f, 3f, 1f)
        val handler = ModelHandler.of(uploads, figure)
        handler.use {
            val material = Material.unlit()
            var sequentialReads = 0
            val static = object : MeshProvider {
                override val meshes = object : List<Mesh> by handler.meshes {
                    override fun get(index: Int): Mesh {
                        sequentialReads++
                        return handler.meshes[index]
                    }
                }
            }
            renderer.draw(static, material, parent)
            assertEquals(2, renderer.entries.size)
            assertTrue(renderer.entries.all { it.second === parent })
            assertEquals(0, sequentialReads)
            renderer.entries.clear()

            handler.position(2f, 0f, 0f)
            handler.playAnimation("up")
            handler.tick(0.5f)
            handler.forEachPosedMesh { mesh, pose -> renderer.draw(mesh, material, pose) }
            val direct = renderer.entries.toList()
            renderer.entries.clear()
            renderer.draw(handler, material)
            assertEquals(2, renderer.entries.size)
            for (index in handler.meshes.indices) {
                assertSame(handler.meshes[index], renderer.entries[index].first)
                assertSame(direct[index].second, renderer.entries[index].second)
            }
            renderer.entries.clear()
            renderer.draw(handler, material, parent)
            assertEquals(Vector3F(4f, 3f, 0f), renderer.entries[0].second.transform(Vector3F.ZERO))
            assertEquals(Vector3F(4f, 0f, 0f), renderer.entries[1].second.transform(Vector3F.ZERO))
            assertFailsWith<IndexOutOfBoundsException> { (handler as PosedMeshProvider).meshTransform(2) }
        }
        assertFailsWith<IllegalStateException> { handler.forEachPosedMesh { _, _ -> error("Closed handler was visited") } }
    }

    @Test
    fun closesPartialSectionUploads() {
        val built = model(texture) {
            for (name in listOf("first", "second")) {
                group(name) { cube { setTo(1f, 1f, 1f); faces(Face.NORTH) {} } }
            }
        }
        uploads.failAt = 2
        assertFailsWith<IllegalStateException> { ModelHandler.of(uploads, built) }
        assertEquals(1, uploads.closed)
        assertEquals(1, atlas.closed)
    }

    @Test
    fun releasesGpuOnWriterFailure() {
        val built = model(texture) {
            for (name in listOf("first", "second")) {
                group(name) { cube { setTo(1f, 1f, 1f); faces(Face.NORTH) {} } }
            }
        }
        uploads.failWriterCloseAt = 2
        uploads.failGpuCloseAt = 2
        val error = assertFailsWith<IllegalStateException> { ModelHandler.of(uploads, built) }
        assertSame(uploads.writerFailure, error)
        assertEquals(listOf(uploads.gpuFailure), error.suppressedExceptions)
        assertEquals(2, uploads.closed)
        assertEquals(1, atlas.closed)
    }

    @Test
    fun preservesGeometryWriteFailure() {
        val badUv = IllegalArgumentException("Invalid fixture UV")
        val face = object : CubeFace by SimpleCubeFace() {
            override val uvMin: Vector2I get() = throw badUv
        }
        val cube = SimpleCube(to = Vector3F.ONE, faces = mutableMapOf(Face.NORTH to face))
        uploads.failWriterCloseAt = 1
        val error = assertFailsWith<IllegalArgumentException> { ModelHandler.of(uploads, model(texture) { addCube(cube) }) }
        assertSame(badUv, error)
        assertEquals(listOf(uploads.writerFailure), error.suppressedExceptions)
        assertEquals(0, uploads.closed)
        assertEquals(1, atlas.closed)
    }

    @Test
    fun keepsRotatedCubeBounds() {
        val cube = SimpleCube(to = Vector3F(2f, 1f, 1f), rotation = Vector3F(0f, 0f, 90f))
        assertEquals(-1f, cube.aabb.min.x, 0.00001f)
        assertEquals(2f, cube.aabb.max.y, 0.00001f)
        cube.translate(3f, 0f, 0f)
        assertEquals(Vector3F(3f, 0f, 0f), cube.pivot)
        assertEquals(2f, cube.aabb.min.x, 0.00001f)
        assertEquals(3f, cube.aabb.max.x, 0.00001f)
        assertEquals(2f, cube.aabb.max.y, 0.00001f)
        val rotated = model(texture) { addCube(cube) }
        ModelHandler.of(uploads, rotated).use { handler ->
            assertEquals(cube.aabb.min.x, handler.aabb.min.x, 0.00001f)
            assertEquals(cube.aabb.max.y, handler.aabb.max.y, 0.00001f)
        }
    }

    @Test
    fun handlesEmptyModelBounds() {
        ModelHandler.of(uploads, model(texture) {}).use { handler ->
            assertTrue(handler.meshes.isEmpty())
            assertTrue(uploads.words.isEmpty())
            handler.position(1f, 2f, 3f)
            assertEquals(Vector3F(1f, 2f, 3f), handler.aabb.min)
            assertEquals(handler.aabb.min, handler.aabb.max)
        }
    }

    private class RecordingRenderer : Renderer {

        val entries = mutableListOf<Pair<Mesh, Matrix4>>()
        override val statistics = RenderStats()
        override fun begin(viewProjection: Matrix4, target: RenderTarget?) = Unit
        override fun end() = Unit
        override fun cancel() = Unit
        override fun close() = Unit

        override fun draw(mesh: Mesh, material: Material, transform: Matrix4, tint: Color) {
            entries.add(mesh to transform)
        }
    }

    private class TestAtlas : TextureAtlas {

        var closed = 0
        override val width = 1
        override val height = 1
        override fun bind() = Unit
        override fun unbind() = Unit
        override fun cleanup() { closed++ }
    }

    private class Uploads : Drawer, VertexBuffer.Factory {

        val words = mutableListOf<Int>()
        var failAt = 0
        var failWriterCloseAt = 0
        var failGpuCloseAt = 0
        val writerFailure = IllegalStateException("Test writer did not close")
        val gpuFailure = IllegalStateException("Test GPU close failed")
        var closed = 0
        private var uploads = 0

        override fun begin(mode: DrawerMode, format: VertexFormat, bufferSize: Int): DrawBuffer {
            words.add(bufferSize)
            val writer = DrawBuffer.of(mode, format, bufferSize)
            if (words.size != failWriterCloseAt) return writer
            return object : DrawBuffer by writer {
                override fun close() {
                    writer.close()
                    throw writerFailure
                }
            }
        }

        override fun draw(buffer: VertexBuffer) = error("Unexpected draw")
        override fun draw(matrix: Matrix4, buffer: VertexBuffer) = error("Unexpected draw")

        override fun create(mode: DrawerMode, format: VertexFormat, buffer: PlatformBuffer, vertices: Int): VertexBuffer {
            uploads++
            val ordinal = uploads
            check(ordinal != failAt) { "Expected upload failure" }
            assertTrue(vertices == 0 || buffer.remaining() >= vertices * format.nextOffset)
            return object : VertexBuffer {
                override val mode = mode
                override val format = format
                override val vertices = vertices
                override val size = vertices * format.nextOffset
                override fun bind() = Unit
                override fun unbind() = Unit
                override fun cleanup() {
                    closed++
                    if (ordinal == failGpuCloseAt) throw gpuFailure
                }
                override fun write(buffer: PlatformBuffer, vertices: Int) = error("Unexpected rewrite")
            }
        }
    }
}
