package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.PolygonMode
import arc.graphics.RasterState
import arc.graphics.RenderContext
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue

/** Count real fragments to distinguish independent point, wireframe and filled polygon modes. */
internal object VulkanPolygonModeChecks {

    private const val POINTS = 3
    private const val VERTEX = """
        layout(location = 0) in vec3 position;
        void main() { gl_PointSize = 1.0; gl_Position = vec4(position, 1.0); }
    """
    private const val FRAGMENT = "out vec4 color; void main() { color = vec4(1); }"

    fun verify(application: Application) {
        val physical = VkApplication.physicalDevice
        val lines = physical.features.fillModeNonSolid()
        val points = lines && (physical.profile.portability?.pointPolygons ?: true)
        DriverLifetime().use { lifetime ->
            val shader = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, FRAGMENT) }
            fun draw(context: RenderContext, mode: PolygonMode) {
                context.setRaster(RasterState(polygonMode = mode))
                shader.bind()
                VulkanDrawChecks.drawTriangle(context)
            }
            val filled = fragments(application) { draw(it, PolygonMode.FILL) }
            val wireframe = fragments(application) { context ->
                if (lines) draw(context, PolygonMode.LINE)
                else assertThrows(IllegalArgumentException::class.java) { draw(context, PolygonMode.LINE) }
            }
            val vertices = fragments(application) { context ->
                if (points) draw(context, PolygonMode.POINT)
                else assertThrows(IllegalArgumentException::class.java) { draw(context, PolygonMode.POINT) }
            }
            assertTrue(filled > POINTS)
            if (lines) assertTrue(wireframe > POINTS && wireframe < filled) else assertEquals(0, wireframe)
            assertEquals(if (points) POINTS else 0, vertices)
        }
    }

    private fun fragments(application: Application, draw: (RenderContext) -> Unit): Int {
        val context = application.renderContext
        context.beginFrame()
        try {
            context.beginScopedPass().use {
                context.disableDepthTest()
                context.disableCull()
                context.clearTarget(0f, 0f, 0f, 1f)
                draw(context)
            }
        } finally {
            context.endFrame()
        }
        val pixels = application.captureFrame().pixels
        var fragments = 0
        for (offset in pixels.indices step 4) {
            if (pixels[offset] != 0.toByte()) fragments++
        }
        return fragments
    }
}
