package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GraphicsDevice
import arc.graphics.MemoryUsage
import arc.graphics.PixelRect
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexLayout
import arc.shader.ShaderInstance
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import org.junit.jupiter.api.Assertions.assertEquals
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_VERTEX_BUFFER_BIT
import org.lwjgl.vulkan.VK10.VK_FORMAT_R32G32B32_SFLOAT
import org.lwjgl.vulkan.VK10.VK_FORMAT_UNDEFINED
import org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceFormatProperties
import org.lwjgl.vulkan.VkFormatProperties

/** Inactive streams do not affect a program, but active strides, formats, offsets and sparse binding indices do. */
internal object VulkanPipelineInputChecks {

    private const val FRAMES = 3
    private const val VERTICES = 3
    private const val RED = 0xFFFF0000.toInt()
    private const val GREEN = 0xFF00FF00.toInt()
    private const val BLUE = 0xFF0000FF.toInt()
    private const val RED_BYTES = 0xFF0000FF.toInt()
    private const val GREEN_SHORTS = 0x00010000
    private const val POSITION = """
        layout(location = 0) in vec3 position;
        void main() { gl_Position = vec4(position, 1.0); }
    """
    private const val NO_INPUT = """
        void main() {
            vec2 uv = vec2((gl_VertexIndex << 1) & 2, gl_VertexIndex & 2);
            gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
        }
    """
    private const val VERTEX_COLOR = """
        layout(location = 0) in vec3 position;
        layout(location = 1) in vec4 tint;
        out vec4 paint;
        void main() { gl_Position = vec4(position, 1.0); paint = vec4(tint.rg, 0.0, 1.0); }
    """
    private const val FRAGMENT_COLOR = """
        in vec4 paint;
        out vec4 color;
        void main() { color = paint; }
    """

    fun verify(application: Application) {
        DriverLifetime().use { lifetime ->
            val recording = Recording(application, lifetime)
            repeat(FRAMES) {
                recording.render()
                recording.checkPixels()
            }
        }
        VulkanVertexUseChecks.verify(application)
        VulkanPortabilityChecks.verify(application)
        verifyNativeFormats()
        VulkanClipChecks.verify(application)
    }

    private fun verifyNativeFormats() {
        val physical = VkApplication.physicalDevice
        MemoryStack.stackPush().use { stack ->
            val raw = VkFormatProperties.malloc(stack)
            for (format in listOf(VK_FORMAT_R32G32B32_SFLOAT, VK_FORMAT_UNDEFINED)) {
                vkGetPhysicalDeviceFormatProperties(physical.handle, format, raw)
                val expected = raw.bufferFeatures() and VK_FORMAT_FEATURE_VERTEX_BUFFER_BIT != 0
                repeat(3) { assertEquals(expected, physical.vertexFormats.supports(format, stack)) }
            }
        }
    }

    private class Recording(private val application: Application, lifetime: DriverLifetime) {

        private val context = application.renderContext
        private val position = lifetime.acquire { VulkanDrawChecks.compile(POSITION, "out vec4 color; void main() { color = vec4(1,0,0,1); }") }
        private val none = lifetime.acquire { VulkanDrawChecks.compile(NO_INPUT, "out vec4 color; void main() { color = vec4(0,0,1,1); }") }
        private val color = lifetime.acquire { VulkanDrawChecks.compile(VERTEX_COLOR, FRAGMENT_COLOR) }
        private val streams = Streams(context.device, lifetime)
        private val meshes = streams.meshes()
        private val bands = 2 * meshes.size + 2
        private var band = 0

        fun render() {
            context.beginFrame()
            try {
                context.beginScopedPass().use {
                    context.disableDepthTest()
                    context.disableCull()
                    context.clearTarget(0f, 0f, 0f, 1f)
                    recordBands()
                }
            } finally {
                context.endFrame()
            }
        }

        private fun recordBands() {
            band = 0
            draw(position, meshes)
            draw(none, meshes)
            draw(color, listOf(streams.rgba, streams.shorts))
        }

        private fun draw(program: ShaderInstance, group: List<Mesh>) {
            val metrics = application.window.metrics
            program.bind()
            for (mesh in group) {
                val left = band * metrics.framebufferWidth / bands
                val right = ++band * metrics.framebufferWidth / bands
                context.setScissor(PixelRect(left, 0, right - left, metrics.framebufferHeight))
                context.drawer.draw(mesh)
            }
        }

        fun checkPixels() {
            val image = application.captureFrame()
            repeat(bands) { index ->
                val expected = when {
                    index < meshes.size -> RED
                    index < 2 * meshes.size -> BLUE
                    index == bands - 2 -> RED
                    else -> GREEN
                }
                assertEquals(expected, image.argb((2 * index + 1) * image.width / (2 * bands), image.height / 2))
            }
        }
    }

    private class Streams(private val device: GraphicsDevice, private val lifetime: DriverLifetime) {

        private val coords = floatArrayOf(-1f, -1f, 0f, 3f, -1f, 0f, -1f, 3f, 0f)
        private val position = VertexFormatElement.POSITION
        private val color = VertexFormatElement.COLOR
        private val overlay = VertexFormatElement.OVERLAY
        val rgba = Mesh(view(format(position, color), packed(RED_BYTES, prefix = false)))
        val shorts = Mesh(view(format(position, overlay), packed(GREEN_SHORTS, prefix = false)))

        fun meshes(): List<Mesh> {
            val positions = view(format(position), IntArray(coords.size) { coords[it].toRawBits() })
            val colors = view(format(color), IntArray(VERTICES) { RED_BYTES })
            val uvs = view(format(VertexFormatElement.UV), IntArray(VERTICES * 2))
            val prefixed = view(format(color, position), packed(RED_BYTES, prefix = true))
            val split = VertexBinding(positions.format, locations = mapOf(0 to 0))
            fun sparse(ignored: VertexBufferView): Mesh {
                val layout = VertexLayout(listOf(VertexBinding(ignored.format, locations = mapOf(0 to 1)), split))
                return Mesh(listOf(ignored, positions), layout = layout)
            }
            val prefixedLayout = VertexLayout(listOf(VertexBinding(prefixed.format, locations = mapOf(0 to 1, 1 to 0))))
            return listOf(
                Mesh(positions), Mesh(listOf(positions, colors)), Mesh(listOf(positions, uvs)), Mesh(listOf(positions, colors, uvs)),
                rgba, shorts, Mesh(listOf(prefixed), layout = prefixedLayout), sparse(colors), sparse(uvs)
            )
        }

        private fun format(vararg elements: VertexFormatElement): VertexFormat {
            val builder = VertexFormat.builder()
            elements.forEach(builder::add)
            return builder.build()
        }

        private fun packed(extra: Int, prefix: Boolean): IntArray = IntArray(VERTICES * 4) { index ->
            val component = index % 4 - if (prefix) 1 else 0
            if (component in 0 until 3) coords[index / 4 * 3 + component].toRawBits() else extra
        }

        private fun view(format: VertexFormat, words: IntArray): VertexBufferView {
            val bytes = words.size * Int.SIZE_BYTES
            val buffer = lifetime.acquire { device.createBuffer(BufferDescription(bytes.toLong(), setOf(BufferUsage.VERTEX), MemoryUsage.DYNAMIC)) }
            val source = BufferFactory.Default.allocate(bytes, ByteOrder.LITTLE_ENDIAN)
            try {
                words.forEach(source::writeInt)
                source.position(0)
                buffer.write(source)
            } finally {
                source.freeNativeMemory()
            }
            return lifetime.acquire { VertexBufferView(BufferRange(buffer), format, vertices = VERTICES) }
        }
    }
}
