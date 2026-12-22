package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.DrawBuffer
import arc.graphics.DrawerMode
import arc.graphics.PixelRect
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import org.junit.jupiter.api.Assertions.assertEquals

internal object VulkanDescriptorChecks {

    private const val BANDS = 4
    private const val DRAWS = 8
    private const val GREEN = "green"
    private const val VERTEX = """
        layout(location = 0) in vec3 position;
        void main() { gl_Position = vec4(position, 1.0); }
    """

    fun verifyDynamicDraws(application: Application) {
        val context = application.renderContext
        val limit = VkApplication.physicalDevice.limits.maxPushConstantsSize()
        val padding = (0..limit / 64).joinToString("\n") { "uniform mat4 padding$it;" }
        val fragment = """
            $padding
            uniform sampler2D image;
            uniform float green;
            out vec4 color;
            void main() { color = vec4(texture(image, vec2(0.5)).r, green, texture(image, vec2(0.5)).b, 1); }
        """
        DriverLifetime().use { lifetime ->
            val shader = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, fragment) }
            val red = lifetime.acquire { context.createRgbaTexture(1, 1, byteArrayOf(-1, 0, 0, -1)) }
            val blue = lifetime.acquire { context.createRgbaTexture(1, 1, byteArrayOf(0, 0, -1, -1)) }
            val mesh = Mesh(lifetime.acquire { triangle() })
            val section = MeshSection(0, mesh.count)
            shader.setUniform(GREEN, 0f)
            // Recycle a submitted frame. Identical values must not borrow a slice from an earlier frame.
            repeat(3) {
                context.beginFrame()
                try {
                    context.beginScopedPass().use {
                        context.disableDepthTest()
                        context.disableCull()
                        shader.bind()
                        val width = application.window.metrics.framebufferWidth / BANDS
                        val height = application.window.metrics.framebufferHeight
                        for (band in 0 until BANDS) {
                            if (band == 0) context.bindTexture(red)
                            if (band == 1) shader.setUniform(GREEN, 1f)
                            if (band == 2) context.bindTexture(blue)
                            if (band == 3) shader.setUniform(GREEN, 0f)
                            context.setScissor(PixelRect(band * width, 0, width, height))
                            repeat(DRAWS) { context.drawer.draw(mesh, section) }
                        }
                    }
                } finally {
                    context.endFrame()
                }
            }
            val result = application.captureFrame()
            val expected = intArrayOf(0xFFFF0000.toInt(), 0xFFFFFF00.toInt(), 0xFF00FFFF.toInt(), 0xFF0000FF.toInt())
            expected.forEachIndexed { index, color ->
                assertEquals(color, result.argb((index * 2 + 1) * result.width / (BANDS * 2), result.height / 2))
            }
        }
    }

    private fun triangle(): VertexArrayBuffer {
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        return DrawBuffer.of(DrawerMode.TRIANGLES, format).use { vertices ->
            vertices.addVertex(-1f, -1f, 0f)
            vertices.addVertex(3f, -1f, 0f)
            vertices.addVertex(-1f, 3f, 0f)
            vertices.buildArray()
        }
    }
}
