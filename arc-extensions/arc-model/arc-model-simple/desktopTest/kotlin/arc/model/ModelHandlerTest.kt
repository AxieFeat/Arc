package arc.model

import arc.ArcObjectProvider
import arc.graphics.DrawBuffer
import arc.graphics.Drawer
import arc.graphics.DrawerMode
import arc.graphics.ModelHandler
import arc.graphics.RenderContext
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
import arc.model.cube.FaceUvRotation
import arc.model.cube.SimpleCube
import arc.model.cube.SimpleCubeFace
import arc.model.texture.ModelTexture
import arc.renderer.ForwardRenderer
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
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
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
    fun rotatesAtlasUvWithoutRepacking() {
        fun pack(turn: FaceUvRotation): ByteBuffer {
            val result = model(texture) {
                cube {
                    setTo(1f, 1f, 1f)
                    faces { setUvMin(2, 2); setUvMax(8, 6); rotation(turn) }
                }
            }
            ModelHandler.of(uploads, result).close()
            return ByteBuffer.wrap(uploads.packed.last()).order(ByteOrder.LITTLE_ENDIAN)
        }
        val rest = pack(FaceUvRotation.NONE)
        for (turn in FaceUvRotation.entries) {
            val rotated = pack(turn)
            for (vertex in 0 until 36) {
                val offset = vertex * 24
                for (field in listOf(0, 4, 8, 20)) {
                    assertEquals(rest.getInt(offset + field), rotated.getInt(offset + field))
                }
                val u = (rest.getFloat(offset + 12) - 0.125f) / 0.375f
                val v = (rest.getFloat(offset + 16) - 0.25f) / 0.5f
                val (su, sv) = when (turn) {
                    FaceUvRotation.NONE -> u to v
                    FaceUvRotation.CLOCKWISE_90 -> v to 1f - u
                    FaceUvRotation.HALF_TURN -> 1f - u to 1f - v
                    FaceUvRotation.COUNTERCLOCKWISE_90 -> 1f - v to u
                }
                assertEquals(0.125f + su * 0.375f, rotated.getFloat(offset + 12))
                assertEquals(0.25f + sv * 0.5f, rotated.getFloat(offset + 16))
            }
        }
    }

    @Test
    fun rejectsInvalidFaceRotation() {
        val face = object : CubeFace by SimpleCubeFace() {
            override val rotation = 45f
        }
        val cube = SimpleCube(to = Vector3F.ONE, faces = mutableMapOf(Face.NORTH to face))
        assertFailsWith<IllegalArgumentException> { ModelHandler.of(uploads, model(texture) { addCube(cube) }) }
        assertEquals(0, uploads.closed)
        assertEquals(1, atlas.closed)
    }

    @Test
    fun buildsFormatsForVisibleParts() {
        val prepared = List(2) { VertexFormat.builder() }
        var requests = 0
        ArcObjectProvider.register<VertexFormat.Builder>({ prepared[requests++] }, true)
        try {
            val built = model(texture) {
                group("empty") { cube { setTo(2f, 2f, 2f) } }
                group("near") { cube { setTo(1f, 1f, 1f); faces(Face.NORTH) {} } }
                group("empty-again") {}
                group("far") { cube { setTo(1f, 1f, 1f); faces(Face.SOUTH) {} } }
            }
            ModelHandler.of(uploads, built).use { assertEquals(2, it.meshes.size) }
            assertEquals(2, requests)
        } finally {
            ArcObjectProvider.bootstrap()
        }
    }

    @Test
    fun capturesUploadedSectionBounds() {
        val figure = model(texture) {
            group("valid") {
                cube { setFrom(1f, 0f, 2f); setTo(2f, 1f, 7f); setRotation(0f, 0f, 90f); faces(Face.NORTH) {} }
                cube { setFrom(100f, 0f, 0f); setTo(101f, 4f, 8f) }
            }
            group("invalid") {
                cube { setFrom(Float.NaN, 0f, 0f); setTo(1f, 1f, 1f); faces(Face.NORTH) {} }
            }
        }
        uploads.translation = Vector3F(0.5f, -1f, 2f)
        val handler = ModelHandler.of(uploads, figure)
        val view = handler.cullableGeometry
        handler.use {
            assertSame(view, handler.cullableGeometry)
            val actual = assertNotNull(view.meshes[0].bounds)
            val packed = ByteBuffer.wrap(uploads.packed.first()).order(ByteOrder.LITTLE_ENDIAN)
            val points = List(6) { vertex ->
                val start = vertex * 24
                Vector3F(packed.getFloat(start), packed.getFloat(start + 4), packed.getFloat(start + 8))
            }
            assertEquals(Vector3F(points.minOf { it.x }, points.minOf { it.y }, points.minOf { it.z }), actual.min)
            assertEquals(Vector3F(points.maxOf { it.x }, points.maxOf { it.y }, points.maxOf { it.z }), actual.max)
            assertEquals(4f, actual.min.z)
            assertEquals(actual.min.z, actual.max.z)
            assertNull(handler.meshes[0].bounds)
            assertSame(handler.meshes[0].vertices.single(), view.meshes[0].vertices.single())
            assertSame(handler.meshes[0].layout, view.meshes[0].layout)
            assertNull(view.meshes[1].bounds)
            assertSame(handler.meshes[1], view.meshes[1])
            val type = RenderContext::class.java
            val noGpu = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ -> error("Unexpected GPU call: ${method.name}") }
            val context = type.cast(noGpu)
            ForwardRenderer(context).use { renderer ->
                val material = Material.unlit()
                fun culled(provider: MeshProvider, parent: Matrix4): Int {
                    renderer.begin(Matrix4.IDENTITY)
                    try {
                        renderer.draw(provider, material, parent)
                        assertEquals(2, renderer.statistics.submitted)
                        return renderer.statistics.culled
                    } finally {
                        renderer.cancel()
                    }
                }
                assertEquals(0, culled(handler, Matrix4.IDENTITY))
                assertEquals(1, culled(view, Matrix4.IDENTITY))
                assertEquals(0, culled(view, Matrix4.IDENTITY.translated(0f, 0f, -4f)))
            }
            handler.position(3f, 2f, 1f)
            assertSame(actual, view.meshes[0].bounds)
        }
        assertFailsWith<IllegalStateException> { view.meshes }
        assertFailsWith<IllegalStateException> { handler.cullableGeometry }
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
        override val width = 16
        override val height = 8
        override fun bind() = Unit
        override fun unbind() = Unit
        override fun cleanup() { closed++ }
    }

    private class Uploads : Drawer, VertexBuffer.Factory {

        val words = mutableListOf<Int>()
        val packed = mutableListOf<ByteArray>()
        var translation = Vector3F.ZERO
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
            writer.setTranslation(translation.x, translation.y, translation.z)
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
            packed.add(ByteArray(vertices * format.nextOffset) { buffer[it] })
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
