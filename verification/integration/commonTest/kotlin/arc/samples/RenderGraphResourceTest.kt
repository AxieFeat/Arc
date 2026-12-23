package arc.samples

import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.GraphicsDevice
import arc.graphics.RenderTarget
import arc.graphics.StorageImage
import arc.renderer.RenderFeature
import arc.renderer.RenderFrame
import arc.renderer.RenderGraph
import arc.renderer.RenderGraphBuilder
import korlibs.math.geom.Matrix4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

internal class RenderGraphResourceTest : GeometryFixture() {

    @Test
    fun restoresDeclaredTextureUnits() {
        val recording = RecordingContext(device)
        val vertices = device.createBuffer(BufferDescription(16, setOf(BufferUsage.VERTEX)))
        val texture = object : StorageImage {
            override fun bind() {
                // This fake tracks lifetime without binding a GPU resource.
            }
            override fun unbind() {
                // This fake tracks lifetime without binding a GPU resource.
            }
            override fun cleanup() {
                error("Graph must not own imported images")
            }
        }
        vertices.use {
            RenderGraph(recording) {
                import("commands", vertices)
                import("color", texture)
                import("screen")
                val units = mutableSetOf(0, 1)
                pass("upload", emptySet(), "commands", textureUnits = emptySet()) {
                    assertSame(vertices, buffer("commands"))
                    assertFailsWith<IllegalArgumentException> { image("color") }
                    assertFailsWith<IllegalArgumentException> { image("commands") }
                }
                pass("compute", setOf("commands"), "color", textureUnits = units) {
                    assertSame(vertices, buffer("commands"))
                    assertSame(texture, image("color"))
                }
                units.clear()
                pass("present", setOf("color"), "screen") {
                    assertSame(texture, image("color"))
                    assertFailsWith<IllegalArgumentException> { buffer("commands") }
                    assertFailsWith<IllegalArgumentException> { buffer("screen") }
                }
            }.use { graph ->
                graph.execute(RenderFrame(Matrix4.IDENTITY, 1, 1))
            }
        }
        assertEquals(listOf(emptySet(), setOf(0, 1), null), recording.captures)
        assertEquals(3, recording.restores)
        assertEquals(1, recording.binds)
    }

    @Test
    fun invalidUnitKeepsPassName() {
        val graph = RenderGraphBuilder()
        graph.import("back")
        assertFailsWith<IllegalArgumentException> {
            graph.pass("write", emptySet(), "back", textureUnits = setOf(-1)) {}
        }
        graph.pass("write", emptySet(), "back") {}
        assertEquals(listOf("write"), graph.order())
    }

    @Test
    fun callbacksProtectLiveResources() {
        val recording = RecordingContext(device)
        val frame = RenderFrame(Matrix4.IDENTITY, 1, 1)
        var owner: RenderGraph? = null
        var declarations = 0
        var displays = 0
        RenderGraph(recording) {
            declarations++
            val graph = checkNotNull(owner)
            if (declarations == 1) graph.invalidate()
            import("screen")
            pass("present", emptySet(), "screen") {
                assertFailsWith<IllegalStateException> { graph.close() }
                assertFailsWith<IllegalStateException> { graph.execute(frame) }
                assertFailsWith<IllegalStateException> { graph.compose {} }
                displays++
            }
        }.use { graph ->
            owner = graph
            repeat(3) { graph.execute(frame) }
            assertEquals(2, declarations)
            assertEquals(2, graph.compilations)
            assertEquals(3, displays)
            assertEquals(3, recording.restores)
        }
    }

    @Test
    fun retriesFailedCompilation() {
        val frame = RenderFrame(Matrix4.IDENTITY, 1, 1)
        var attempts = 0
        var displays = 0
        RenderGraph(RecordingContext(device)) {
            check(++attempts != 2) { "Injected setup failure" }
            import("screen")
            pass("present", emptySet(), "screen") { displays++ }
        }.use { graph ->
            graph.execute(frame)
            val dump = graph.dump
            graph.invalidate()
            assertFailsWith<IllegalStateException> { graph.execute(frame) }
            assertEquals(dump, graph.dump)
            assertEquals(1, graph.compilations)
            graph.execute(frame)
            assertEquals(2, graph.compilations)
            assertEquals(2, displays)
        }
    }

    @Test
    fun closeReleasesEveryFeature() {
        val closed = mutableListOf<Int>()
        val graph = RenderGraph(RecordingContext(device)) {}
        for (index in 1..3) {
            graph.install(object : RenderFeature {
                override fun setup(graph: RenderGraphBuilder) {
                    // A close-only fixture contributes no graph passes.
                }

                override fun close() {
                    closed.add(index)
                    check(index == 1) { "feature $index" }
                }
            })
        }
        val failure = assertFailsWith<IllegalStateException> { graph.close() }
        assertEquals("feature 3", failure.message)
        assertEquals("feature 2", failure.suppressedExceptions.single().message)
        graph.close()
        assertEquals(listOf(3, 2, 1), closed)
        assertFailsWith<IllegalStateException> { graph.invalidate() }
    }

    private class RecordingContext(override val device: GraphicsDevice) : TestRenderContext() {

        val captures = mutableListOf<Set<Int>?>()
        var restores = 0
        var binds = 0

        override fun beginScopedPass(textureUnits: Set<Int>?): AutoCloseable {
            captures.add(textureUnits)
            return AutoCloseable { restores++ }
        }

        override fun bindTarget(target: RenderTarget?) {
            assertNull(target)
            binds++
        }
    }
}
