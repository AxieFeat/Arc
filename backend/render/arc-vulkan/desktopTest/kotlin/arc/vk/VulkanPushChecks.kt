package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.ComputeBinding
import arc.graphics.MemoryUsage
import arc.graphics.PixelRect
import arc.graphics.RenderContext
import arc.graphics.StorageAccess
import arc.graphics.StorageBuffer
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.vk.shader.VkShaderInstance
import korlibs.math.geom.Vector4F
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10

@Suppress("MagicNumber") // Each band exercises a different state transition on the same command buffer.
internal object VulkanPushChecks {

    private const val FRAMES = 3
    private const val BANDS = 8
    private const val DRAWS = 4
    private const val VERTEX = """
        in vec3 position;
        void main() { gl_Position = vec4(position, 1.0); }
    """
    private const val FRAGMENT = """
        uniform vec4 tint;
        out vec4 color;
        void main() { color = tint; }
    """
    private val red = Vector4F(1f, 0f, 0f, 1f)
    private val green = Vector4F(0f, 1f, 0f, 1f)
    private val blue = Vector4F(0f, 0f, 1f, 1f)

    fun verifyPush(application: Application) {
        DriverLifetime().use { lifetime ->
            val recording = Recording(application, lifetime)
            repeat(FRAMES) { index ->
                recording.render(index)
                verifyBands(application)
            }
            recording.verifyCompute()
        }
    }

    private fun verifyBands(application: Application) {
        val image = application.captureFrame()
        val width = image.width / BANDS
        val redPixel = 0xFFFF0000.toInt()
        val greenPixel = 0xFF00FF00.toInt()
        val bluePixel = 0xFF0000FF.toInt()
        val expected = intArrayOf(redPixel, redPixel, bluePixel, redPixel, redPixel, greenPixel, greenPixel, redPixel)
        expected.forEachIndexed { index, color ->
            assertEquals(color, image.argb(index * width + width / 2, image.height / 2))
        }
    }

    private class Recording(private val application: Application, lifetime: DriverLifetime) {

        private val context = application.renderContext
        private val first = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, FRAGMENT) as VkShaderInstance }
        private val second = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, FRAGMENT) }
        private val mesh = Mesh(lifetime.acquire { VulkanDrawChecks.fullscreenTriangle() })
        private val section = MeshSection(0, mesh.count)
        private val compute = if (context.capabilities.compute) Compute(context, lifetime) else null
        private val raw = if (context.device.capabilities.accelerationStructures) VulkanAccess(context.device, 1) else null

        fun render(frame: Int) {
            context.beginFrame()
            try {
                context.beginScopedPass().use {
                    context.disableDepthTest()
                    context.disableCull()
                    for (band in 0 until BANDS) {
                        drawBand(band, frame)
                    }
                }
            } finally {
                context.endFrame()
            }
        }

        private fun drawBand(band: Int, frame: Int) {
            val shader = if (band == 2) second else first
            val value = when (band) {
                2 -> blue
                5, 6 -> green
                else -> red
            }
            // Clobber the current graphics push constants directly; the next Arc draw must re-emit its own red.
            if (band == 4 && raw != null) {
                MemoryStack.stackPush().use { stack ->
                    VK10.vkCmdPushConstants(raw.command, first.program.layout, first.program.stages, 0, stack.floats(0f, 0f, 0f, 0f))
                }
            }
            if (band == 6) compute?.record(frame)
            val width = application.window.metrics.framebufferWidth / BANDS
            context.setScissor(PixelRect(band * width, 0, width, application.window.metrics.framebufferHeight))
            shader.bind()
            repeat(DRAWS) {
                shader.setUniform("tint", value)
                context.drawer.draw(mesh, section)
            }
        }

        fun verifyCompute() {
            compute?.verify()
        }
    }

    private class Compute(context: RenderContext, lifetime: DriverLifetime) {

        private val output = lifetime.acquire {
            context.device.createBuffer(BufferDescription(Int.SIZE_BYTES.toLong(), setOf(BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE)))
        }
        private val read = lifetime.acquire {
            val bytes = Int.SIZE_BYTES.toLong() * FRAMES
            context.device.createBuffer(BufferDescription(bytes, setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK))
        }
        private val bindings = listOf(StorageBuffer(BufferRange(output)))
        private val pipeline = lifetime.acquire {
            context.device.createComputePipeline(
                """
                    #version 450
                    layout(local_size_x = 1) in;
                    layout(push_constant) uniform Constants { uint argument; };
                    layout(std430, binding = 0) writeonly buffer Result { uint word; };
                    void main() { word = argument; }
                """.trimIndent(),
                listOf(ComputeBinding(StorageAccess.WRITE)), 1
            )
        }

        fun record(frame: Int) {
            pipeline.dispatch(bindings, 1, constants = intArrayOf(frame + 1))
            output.copyTo(read, Int.SIZE_BYTES.toLong(), destinationOffset = frame.toLong() * Int.SIZE_BYTES)
        }

        fun verify() {
            assertArrayEquals(byteArrayOf(1, 0, 0, 0, 2, 0, 0, 0, 3, 0, 0, 0), read.read())
        }
    }
}
