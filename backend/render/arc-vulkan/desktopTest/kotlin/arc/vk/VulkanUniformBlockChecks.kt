package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.PixelRect
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.shader.UniformBuffer
import arc.vk.graphics.VkRenderContext
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import org.junit.jupiter.api.Assertions.assertEquals

/** Raw and transactional block updates preserve every bit, including old draws and the caller's cursor. */
internal object VulkanUniformBlockChecks {

    private const val FRAMES = 3
    private const val DRAWS = 4
    private const val WORDS = 4
    private const val BYTES = WORDS * Int.SIZE_BYTES
    private const val SKIP = 3
    private const val NAN_BITS = 0x7FC00001
    private const val ALPHA = 0xFF
    private const val HIGH_BYTE_SHIFT = 24
    private const val VERTEX = """
        in vec3 position;
        void main() { gl_Position = vec4(position, 1.0); }
    """
    private const val FRAGMENT = """
        layout(std140) uniform Keys { uvec4 data; };
        out vec4 color;
        void main() {
            float red = float((data.x ^ data.w ^ (data.w >> 24u)) & 255u) / 255.0;
            color = vec4(red, data.y == 0x80000000u ? 1.0 : 0.0, data.z == 0x7fc00001u ? 1.0 : 0.0, 1.0);
        }
    """
    private val first = intArrayOf(0, Int.MIN_VALUE, NAN_BITS, 0)
    private val second = intArrayOf(0, 0, NAN_BITS, 0)
    private val third = intArrayOf(0, 0, NAN_BITS + 1, 0)
    private val other = intArrayOf(0x31, Int.MIN_VALUE, NAN_BITS, 0xCB)
    private val tail = intArrayOf(0, Int.MIN_VALUE, NAN_BITS, 0x7F000000)
    private val bands = arrayOf(first, first, second, second, third, first, other, first)

    fun verify(application: Application) {
        DriverLifetime().use { lifetime ->
            val recording = Recording(application, lifetime)
            repeat(FRAMES) {
                recording.render()
                verifyPixels(application)
            }
            recording.changeIdleTail()
        }
    }

    private fun verifyPixels(application: Application) {
        val image = application.captureFrame()
        bands.forEachIndexed { index, words ->
            assertEquals(color(words), image.argb((2 * index + 1) * image.width / (2 * bands.size), image.height / 2))
        }
    }

    private fun color(words: IntArray): Int {
        val red = (words[0] xor words[3] xor (words[3] ushr HIGH_BYTE_SHIFT)) and ALPHA
        val green = if (words[1] == Int.MIN_VALUE) ALPHA else 0
        val blue = if (words[2] == NAN_BITS) ALPHA else 0
        return 0xFF000000.toInt() or (red shl 16) or (green shl 8) or blue
    }

    private class Recording(private val application: Application, lifetime: DriverLifetime) {

        private val context = application.renderContext
        private val shader = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, FRAGMENT) }
        private val block = lifetime.acquire { UniformBuffer.of(BYTES) }
        private val mesh = Mesh(lifetime.acquire { VulkanDrawChecks.fullscreenTriangle() })
        private val section = MeshSection(0, mesh.count)
        private val raw = BufferFactory.Default.allocate(SKIP + BYTES, ByteOrder.LITTLE_ENDIAN)

        init {
            lifetime.defer { raw.freeNativeMemory() }
            shader.uploadUniformBuffer("Keys", block)
        }

        fun render() {
            context.beginFrame()
            try {
                context.beginScopedPass().use {
                    context.disableDepthTest()
                    context.disableCull()
                    shader.bind()
                    val metrics = application.window.metrics
                    bands.forEachIndexed { band, words ->
                        val left = band * metrics.framebufferWidth / bands.size
                        val right = (band + 1) * metrics.framebufferWidth / bands.size
                        context.setScissor(PixelRect(left, 0, right - left, metrics.framebufferHeight))
                        repeat(DRAWS) { index ->
                            update(words, if (index == DRAWS - 1) DRAWS - 1 else (index + band) % 3)
                            context.drawer.draw(mesh, section)
                        }
                    }
                }
            } finally {
                context.endFrame()
            }
        }

        fun changeIdleTail() {
            // Recycle all in-flight slots without referencing the block. The published allocation can be updated in place.
            repeat(VkRenderContext.FRAMES_IN_FLIGHT) {
                context.beginFrame()
                context.endFrame()
            }
            context.beginFrame()
            try {
                context.beginScopedPass().use {
                    context.disableDepthTest()
                    context.disableCull()
                    update(tail, 0)
                    shader.bind()
                    context.drawer.draw(mesh, section)
                }
            } finally {
                context.endFrame()
            }
            val image = application.captureFrame()
            assertEquals(color(tail), image.argb(image.width / 2, image.height / 2))
        }

        private fun update(words: IntArray, mode: Int) {
            when (mode) {
                0 -> {
                    raw.position(SKIP)
                    words.forEach(raw::writeInt)
                    raw.position(SKIP)
                    block.update(raw)
                    assertEquals(SKIP, raw.position())
                }
                1 -> {
                    block.update { words.forEach { writeInt(it) } }
                }
                2 -> {
                    words.forEachIndexed { index, value -> block.update(index * Int.SIZE_BYTES, Int.SIZE_BYTES) { writeInt(value) } }
                }
                else -> {
                    block.update { repeat(WORDS) { readInt() } }
                }
            }
        }
    }
}
