package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.PixelRect
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.shader.ShaderInstance
import org.junit.jupiter.api.Assertions.assertEquals

/** Load a family of distinct runtime GLSL programs and check the pixels produced by all native modules. */
internal object VulkanCompilerChecks {

    private const val PROGRAMS = 16
    private const val RED_STEP = 0x11
    private const val VERTEX = """
        in vec3 position;
        void main() { gl_Position = vec4(position, 1.0); }
    """

    fun verify(application: Application) {
        DriverLifetime().use { lifetime ->
            val programs = compilePrograms(lifetime)
            val mesh = Mesh(lifetime.acquire { VulkanDrawChecks.fullscreenTriangle() })
            val section = MeshSection(0, mesh.count)
            val context = application.renderContext
            context.beginFrame()
            try {
                context.beginScopedPass().use {
                    context.disableDepthTest()
                    context.disableCull()
                    val metrics = application.window.metrics
                    programs.forEachIndexed { index, shader ->
                        val left = index * metrics.framebufferWidth / PROGRAMS
                        val right = (index + 1) * metrics.framebufferWidth / PROGRAMS
                        context.setScissor(PixelRect(left, 0, right - left, metrics.framebufferHeight))
                        shader.bind()
                        context.drawer.draw(mesh, section)
                    }
                }
            } finally {
                context.endFrame()
            }
            val image = application.captureFrame()
            for (index in programs.indices) {
                val red = index * RED_STEP
                val expected = 0xFF000000.toInt() or (red shl 16)
                assertEquals(expected, image.argb((2 * index + 1) * image.width / (2 * PROGRAMS), image.height / 2))
            }
        }
    }

    private fun compilePrograms(lifetime: DriverLifetime): List<ShaderInstance> = List(PROGRAMS) { index ->
        val fragment = """
            out vec4 color;
            void main() { color = vec4($index.0 / ${PROGRAMS - 1}.0, 0.0, 0.0, 1.0); }
        """
        lifetime.acquire { VulkanDrawChecks.compile(VERTEX, fragment) }
    }
}
