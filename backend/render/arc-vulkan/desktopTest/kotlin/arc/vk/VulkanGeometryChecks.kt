package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.DrawBuffer
import arc.graphics.DrawerMode
import arc.graphics.GraphicsBuffer
import arc.graphics.GraphicsDevice
import arc.graphics.MemoryUsage
import arc.graphics.PixelRect
import arc.graphics.vertex.IndexBuffer
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import org.junit.jupiter.api.Assertions.assertEquals

@Suppress("MagicNumber") // Each band exercises a distinct change in the indexed vertex streams.
internal object VulkanGeometryChecks {

    private const val BANDS = 8
    private const val VERTICES = 6
    private const val STREAM_BYTES = VERTICES * Int.SIZE_BYTES.toLong()
    private const val VERTEX = """
        layout(location = 0) in vec3 position;
        layout(location = 1) in vec4 tint;
        out vec4 paint;
        void main() { gl_Position = vec4(position, 1); paint = tint; }
    """
    private const val FRAGMENT = """
        in vec4 paint;
        out vec4 color;
        void main() { color = paint; }
    """

    fun verifyStreamBindings(application: Application) {
        val context = application.renderContext
        DriverLifetime().use { lifetime ->
            val streams = Streams(lifetime, context.device)
            val shader = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, FRAGMENT) }
            context.beginFrame()
            try {
                context.beginScopedPass().use {
                    context.clearTarget(0f, 0f, 0f, 1f, depth = true)
                    context.disableDepthTest()
                    context.disableCull()
                    shader.bind()
                    val width = application.window.metrics.framebufferWidth / BANDS
                    val height = application.window.metrics.framebufferHeight
                    for (band in 0 until BANDS) {
                        context.setScissor(PixelRect(band * width, 0, width, height))
                        val mesh = streams.forBand(band)
                        repeat(2) { context.drawer.draw(mesh) }
                    }
                }
            } finally {
                context.endFrame()
            }
            val result = application.captureFrame()
            val colors = longArrayOf(0xFFFF0000, 0xFF0000FF, 0xFFFF00FF, 0xFFFFFF00, 0xFF000000, 0xFF00FFFF, 0xFFFFFF00, 0xFF000000)
            colors.forEachIndexed { index, color ->
                assertEquals(color.toInt(), result.argb((index * 2 + 1) * result.width / (BANDS * 2), result.height / 2))
            }
        }
        VulkanPipelineInputChecks.verify(application)
    }

    private class Streams(lifetime: DriverLifetime, device: GraphicsDevice) {

        private val positions = lifetime.acquire { triangles(collapsed = false).use { it.buildArray() } }
        private val colors = lifetime.acquire {
            device.createBuffer(BufferDescription(2 * STREAM_BYTES, setOf(BufferUsage.VERTEX), MemoryUsage.DYNAMIC))
        }
        private val indices = lifetime.acquire {
            device.createBuffer(BufferDescription(7L * Int.SIZE_BYTES, setOf(BufferUsage.INDEX), MemoryUsage.DYNAMIC))
        }
        private val format = VertexFormat.builder().add(VertexFormatElement.COLOR).build()
        private val views = List(2) { index ->
            lifetime.acquire { VertexBufferView(BufferRange(colors, index * STREAM_BYTES, STREAM_BYTES), format, vertices = VERTICES) }
        }

        init {
            palette(0xFFFF0000.toInt(), 0xFFFF00FF.toInt())
            elements(0)
        }

        fun forBand(band: Int): Mesh {
            if (band == 3) palette(0xFFFFFF00.toInt(), 0xFF00FFFF.toInt()) // Rename a busy color allocation at the same offset.
            if (band == 6) elements(3) // Rename the index allocation without changing type or offset.
            if (band == 7) triangles(collapsed = true).use { positions.write(it) } // Rename the legacy position stream.
            val offset = when (band) {
                0, 1 -> 0L
                2, 3 -> 8L
                else -> 16L
            }
            val type = if (band < 5) IndexType.UINT16 else IndexType.UINT32
            val index = IndexBuffer(BufferRange(indices, offset), type, 3)
            return Mesh(listOf(positions, views[if (band == 0) 0 else 1]), index)
        }

        private fun palette(first: Int, second: Int) {
            // Packed RGBA8 words: positions 0..2 and 3..5 form two full-screen triangles in both streams.
            val words = intArrayOf(0xFF0000FF.toInt(), 0xFF00FF00.toInt(), first, second)
            colors.words(IntArray(2 * VERTICES) { words[it / 3] })
        }

        private fun elements(base: Int) {
            // Three index ranges: UINT16 0,1,2; UINT16 3,4,5; UINT32 base,base+1,base+2.
            // Reading the last range as UINT16 before the type switch gives a degenerate triangle.
            indices.words(intArrayOf(1 shl 16, 2, (4 shl 16) or 3, 5, base, base + 1, base + 2))
        }
    }

    private fun triangles(collapsed: Boolean): DrawBuffer {
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        return DrawBuffer.of(DrawerMode.TRIANGLES, format).apply {
            val far = if (collapsed) -1f else 3f
            repeat(2) {
                addVertex(-1f, -1f, 0f)
                addVertex(far, -1f, 0f)
                addVertex(-1f, far, 0f)
            }
        }
    }

    private fun GraphicsBuffer.words(values: IntArray) {
        val source = BufferFactory.Default.allocate(values.size * Int.SIZE_BYTES, ByteOrder.LITTLE_ENDIAN)
        try {
            values.forEach { source.writeInt(it) }
            source.position(0)
            write(source)
        } finally {
            source.freeNativeMemory()
        }
    }
}
