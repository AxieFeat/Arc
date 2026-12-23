package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GraphicsBuffer
import arc.graphics.MemoryUsage
import arc.graphics.PixelRect
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexLayout
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows

/** An ignored stream may still have queued uploads. Consume it later or supersede it without changing earlier draws. */
internal object VulkanVertexUseChecks {

    private const val VERTICES = 3
    private const val RECORDS = 4
    private const val BYTES = RECORDS * Int.SIZE_BYTES
    private const val RED = 0xFFFF0000.toInt()
    private const val GREEN = 0xFF00FF00.toInt()
    private const val BLUE = 0xFF0000FF.toInt()
    private const val CYAN = 0xFF00FFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()
    private const val VERTEX = """
        layout(location = 0) in vec3 position;
        layout(location = 1) in vec4 tint;
        out vec4 paint;
        void main() { gl_Position = vec4(position, 1.0); paint = tint; }
    """
    private const val FRAGMENT = """
        in vec4 paint;
        out vec4 color;
        void main() { color = paint; }
    """

    fun verify(application: Application) {
        DriverLifetime().use { lifetime ->
            val recording = Recording(application, lifetime)
            recording.render(consume = true)
            recording.checkPixels(RED, CYAN, BLUE)
            recording.render(consume = false)
            recording.checkPixels(RED, BLACK, BLACK)
            recording.checkBytes()
            recording.rejectClosed(lifetime)
        }
    }

    private class Recording(private val application: Application, lifetime: DriverLifetime) {

        private val context = application.renderContext
        private val device = context.device
        private val color = VertexFormat.builder().add(VertexFormatElement.COLOR).build()
        private val positions = lifetime.acquire { VulkanDrawChecks.fullscreenTriangle() }
        private val usage = setOf(BufferUsage.VERTEX, BufferUsage.TRANSFER_SOURCE)
        private val ignored = lifetime.acquire { device.createBuffer(BufferDescription(BYTES.toLong(), usage, MemoryUsage.DYNAMIC)) }
        private val tint = lifetime.acquire { device.createBuffer(BufferDescription(BYTES.toLong(), usage, MemoryUsage.DYNAMIC)) }
        private val read = lifetime.acquire {
            device.createBuffer(BufferDescription(3L * BYTES, setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK))
        }
        private val source = BufferFactory.Default.allocate(BYTES, ByteOrder.LITTLE_ENDIAN)
        private val hidden = lifetime.acquire { VertexBufferView(BufferRange(ignored), color, vertices = VERTICES) }
        private val paint = lifetime.acquire { VertexBufferView(BufferRange(tint), color, vertices = VERTICES) }
        private val both = Mesh(listOf(positions, hidden))
        private val sparse = Mesh(listOf(positions, hidden, paint), layout = VertexLayout(listOf(
            VertexBinding(positions.format), VertexBinding(color, locations = mapOf(0 to 2)), VertexBinding(color, locations = mapOf(0 to 1))
        )))
        private val shader = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, FRAGMENT) }
        private val instanced = lifetime.acquire { VulkanDrawChecks.compile(VERTEX.replace("location = 1", "location = 2"), FRAGMENT) }
        private val instances = lifetime.acquire { InstanceBuffer.create(color, 1, device = device) }

        init {
            lifetime.defer { source.freeNativeMemory() }
            write(ignored, GREEN)
            write(tint, RED)
            instances.update { add(byteArrayOf(0, -1, -1, -1)) }
        }

        fun render(consume: Boolean) {
            context.beginFrame()
            try {
                context.beginScopedPass().use {
                    context.disableDepthTest()
                    context.disableCull()
                    context.clearTarget(0f, 0f, 0f, 1f)
                    ignored.copyTo(read, BYTES.toLong(), destinationOffset = if (consume) 0 else BYTES.toLong())
                    write(ignored, if (consume) BLUE else RED, VERTICES)
                    recordIgnored()
                    if (consume) {
                        setBand(1)
                        instanced.bind()
                        context.drawer.draw(both, instances = instances)
                        setBand(2)
                        shader.bind()
                        context.drawer.draw(both)
                    } else {
                        // This full replacement makes the unconsumed partial staging copy unnecessary.
                        write(ignored, CYAN)
                        ignored.copyTo(read, BYTES.toLong(), destinationOffset = 2L * BYTES)
                    }
                }
            } finally {
                context.endFrame()
            }
        }

        private fun recordIgnored() {
            setBand(0)
            shader.bind()
            context.drawer.draw(sparse)
        }

        private fun setBand(band: Int) {
            val metrics = application.window.metrics
            val left = band * metrics.framebufferWidth / 3
            val right = (band + 1) * metrics.framebufferWidth / 3
            context.setScissor(PixelRect(left, 0, right - left, metrics.framebufferHeight))
        }

        fun checkPixels(vararg colors: Int) {
            val image = application.captureFrame()
            colors.forEachIndexed { index, expected ->
                assertEquals(expected, image.argb((2 * index + 1) * image.width / (2 * colors.size), image.height / 2))
            }
        }

        fun checkBytes() {
            val expected = ByteArray(3 * BYTES)
            for (record in 0 until 3 * RECORDS) {
                val value = when {
                    record < RECORDS || record == 2 * RECORDS - 1 -> GREEN
                    record < 2 * RECORDS -> BLUE
                    else -> CYAN
                }
                val offset = record * Int.SIZE_BYTES
                expected[offset] = (value ushr 16).toByte()
                expected[offset + 1] = (value ushr 8).toByte()
                expected[offset + 2] = value.toByte()
                expected[offset + 3] = (-1).toByte()
            }
            assertArrayEquals(expected, read.read())
        }

        fun rejectClosed(lifetime: DriverLifetime) {
            val closed = lifetime.acquire { VulkanDrawChecks.fullscreenTriangle() }
            closed.cleanup()
            val none = lifetime.acquire {
                VulkanDrawChecks.compile("void main() { gl_Position = vec4(0,0,0,1); }", "out vec4 color; void main() { color = vec4(1); }")
            }
            context.beginFrame()
            try {
                none.bind()
                assertThrows(IllegalStateException::class.java) { context.drawer.draw(Mesh(listOf(positions, closed))) }
                assertThrows(IllegalStateException::class.java) { context.drawer.draw(closed) }
            } finally {
                context.endFrame()
            }
        }

        private fun write(buffer: GraphicsBuffer, argb: Int, records: Int = RECORDS) {
            source.position(0)
            repeat(records) {
                source.writeByte((argb ushr 16).toByte())
                source.writeByte((argb ushr 8).toByte())
                source.writeByte(argb.toByte())
                source.writeByte((-1).toByte())
            }
            source.position(0)
            buffer.write(source, bytes = records * Int.SIZE_BYTES)
        }
    }
}
