package arc.renderer

import arc.ArcObjectProvider
import arc.graphics.DrawerMode
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshBounds
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.util.Color
import com.ditchoom.buffer.PlatformBuffer
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Explicit clip-space fixtures make the expected order visible.
class TransparentDepthTest {

    private val identity = Matrix4.IDENTITY

    @BeforeTest
    fun install() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    @Test
    fun bakedLayersIgnorePivots() {
        val surface = Material.unlit { transparent = true }
        val near = mesh(plane(-0.5f))
        val far = mesh(plane(0.5f))
        val nearPivot = identity.translated(0f, 0f, 0.25f)
        val farPivot = identity.translated(0f, 0f, -0.25f)
        val queue = RenderQueue(RenderStats())
        repeat(2) { order ->
            if (order == 0) queue.add(identity, near, surface, nearPivot, Color.WHITE)
            queue.add(identity, far, surface, farPivot, Color.WHITE)
            if (order != 0) queue.add(identity, near, surface, nearPivot, Color.WHITE)
            assertEquals(listOf(far, near), queue.sorted().map { it.mesh })
            queue.clear()
        }
    }

    @Test
    fun projectsTransformedCenter() {
        val surface = Material.unlit { transparent = true }
        val offset = mesh(MeshBounds(Vector3(-0.2f, -0.5f, -0.25f), Vector3(0.6f, 0.1f, 0.75f)))
        val model = Matrix4.fromRows(
            0f, 0f, -1f, 0.125f,
            0.5f, 0f, 0f, 0f,
            0f, 1f, 0f, 0.5f,
            0f, 0f, 0f, 1f
        )
        val camera = Matrix4.fromRows(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0.5f, 0.25f, 0.5f, 0.25f,
            0.25f, -0.5f, 0.5f, 1f
        )
        val queue = RenderQueue(RenderStats())
        queue.add(camera, offset, surface, model, Color.WHITE)
        // Local (0.2, -0.2, 0.25) becomes world (-0.125, 0.1, 0.3).
        assertEquals(0.3625f / 1.06875f, queue.sorted().single().depth, 0.000001f)
    }

    @Test
    fun groupsOpaqueAndKeepsDepthTies() {
        val opaque = Material.unlit()
        val transparent = Material.unlit { this.transparent = true }
        val first = mesh(null)
        val second = mesh(null)
        val far = identity.translated(0f, 0f, 0.5f)
        val negativeZero = Matrix4.fromRows(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 1f, -0f,
            0f, 0f, 0f, 1f
        )
        val queue = RenderQueue(RenderStats())
        queue.add(identity, second, transparent, negativeZero, Color.RED)
        queue.add(identity, second, opaque, identity, Color.BLACK)
        queue.add(identity, first, transparent, identity, Color.GREEN)
        queue.add(identity, first, opaque, identity, Color.BLUE)
        queue.add(identity, second, transparent, far, Color.YELLOW)
        queue.add(identity, second, opaque, identity, Color.WHITE)
        val expected = listOf(Color.BLACK, Color.WHITE, Color.BLUE, Color.YELLOW, Color.RED, Color.GREEN)
        assertEquals(expected, queue.sorted().map { it.tint })
    }

    @Test
    fun handlesBoundsAcrossTheEye() {
        val surface = Material.unlit { transparent = true }
        val queue = RenderQueue(RenderStats())
        val camera = Matrix4.fromRows(
            1f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            0f, 0f, 0f, 0.25f,
            0f, 0f, -1f, 0f
        )
        val atEye = mesh(MeshBounds(Vector3(-1f, -1f, -1f), Vector3(1f, 1f, 1f)))
        val behindEye = mesh(MeshBounds(Vector3(-1f, -1f, -1f), Vector3(1f, 1f, 2f)))
        val visible = mesh(plane(-1f))
        val noBounds = mesh(null)
        for (mesh in listOf(atEye, behindEye, noBounds, visible)) {
            queue.add(camera, mesh, surface, identity, Color.WHITE)
        }
        val commands = queue.sorted()
        assertTrue(commands.all { it.depth.isFinite() })
        assertEquals(listOf(visible, atEye, behindEye, noBounds), commands.map { it.mesh })
    }

    @Test
    fun avoidsMidpointOverflow() {
        val surface = Material.unlit { transparent = true }
        val bounds = MeshBounds(Vector3(Float.MAX_VALUE * 0.5f, 0f, 0f), Vector3(Float.MAX_VALUE, 0f, 0f))
        val camera = Matrix4.fromRows(
            0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f,
            1f / Float.MAX_VALUE, 0f, 0f, 0f,
            0f, 0f, 0f, 1f
        )
        val queue = RenderQueue(RenderStats())
        queue.add(camera, mesh(bounds), surface, identity, Color.WHITE)
        assertEquals(0.75f, queue.sorted().single().depth, 0.000001f)
    }

    private fun plane(depth: Float) = MeshBounds(Vector3(-0.25f, -0.25f, depth), Vector3(0.25f, 0.25f, depth))

    private fun mesh(bounds: MeshBounds?) = Mesh(listOf(Stream()), bounds = bounds)

    private class Stream : VertexBuffer {

        override val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        override val mode = DrawerMode.TRIANGLES
        override val vertices = 3
        override val size = vertices * format.nextOffset

        override fun write(buffer: PlatformBuffer, vertices: Int) = error("Ordering does not upload buffers")
        override fun bind() = error("Ordering does not bind buffers")
        override fun unbind() = error("Ordering does not unbind buffers")
        override fun cleanup() = Unit
    }
}
