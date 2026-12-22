package arc.samples

import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.RenderTarget
import arc.graphics.StorageImage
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
    fun bindsOnlyDeclaredResourcesAndRestoresDeclaredUnits() {
        val captures = mutableListOf<Set<Int>?>()
        var restores = 0
        var binds = 0
        val recording = object : TestRenderContext() {
            override val device = this@RenderGraphResourceTest.device

            override fun beginScopedPass(textureUnits: Set<Int>?): AutoCloseable {
                captures.add(textureUnits)
                return AutoCloseable { restores++ }
            }

            override fun bindTarget(target: RenderTarget?) {
                assertNull(target)
                binds++
            }
        }
        val vertices = device.createBuffer(BufferDescription(16, setOf(BufferUsage.VERTEX)))
        val texture = object : StorageImage {
            override fun bind() {}
            override fun unbind() {}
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
        assertEquals(listOf(emptySet(), setOf(0, 1), null), captures)
        assertEquals(3, restores)
        assertEquals(1, binds)
    }

    @Test
    fun invalidUnitDoesNotConsumePassName() {
        val graph = RenderGraphBuilder()
        graph.import("back")
        assertFailsWith<IllegalArgumentException> {
            graph.pass("write", emptySet(), "back", textureUnits = setOf(-1)) {}
        }
        graph.pass("write", emptySet(), "back") {}
        assertEquals(listOf("write"), graph.order())
    }
}
