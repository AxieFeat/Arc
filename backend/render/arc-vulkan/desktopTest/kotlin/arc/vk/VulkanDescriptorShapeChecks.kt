package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.PixelRect
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import org.junit.jupiter.api.Assertions.assertEquals

/** Alternating layouts must resolve their own descriptors, including after switching textures and recycling a frame. */
internal object VulkanDescriptorShapeChecks {

    private const val FRAMES = 3
    private const val BANDS = 32
    private const val VERTEX = """
        in vec3 position;
        void main() { gl_Position = vec4(position, 1.0); }
    """
    private const val SINGLE = """
        uniform sampler2D baseImage;
        out vec4 color;
        void main() { color = texture(baseImage, vec2(0.5)); }
    """
    private const val DOUBLE = """
        uniform sampler2D baseImage;
        uniform sampler2D detailImage;
        out vec4 color;
        void main() {
            vec4 source = texture(baseImage, vec2(0.5));
            color = vec4(source.r, texture(detailImage, vec2(0.5)).g, source.b, 1.0);
        }
    """

    fun verify(application: Application) {
        DriverLifetime().use { lifetime ->
            val recording = Recording(application, lifetime)
            repeat(FRAMES) {
                recording.render()
                verifyBands(application)
            }
        }
        VulkanScopeChecks.verify(application)
    }

    private fun verifyBands(application: Application) {
        val image = application.captureFrame()
        val colors = intArrayOf(0xFFFF0000.toInt(), 0xFFFFFF00.toInt(), 0xFF0000FF.toInt(), 0xFF00FFFF.toInt())
        for (band in 0 until BANDS) {
            val base = if (band < BANDS / 2) 0 else 2
            val x = (2 * band + 1) * image.width / (2 * BANDS)
            assertEquals(colors[base + band % 2], image.argb(x, image.height / 2))
        }
    }

    private class Recording(private val application: Application, lifetime: DriverLifetime) {

        private val context = application.renderContext
        private val single = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, SINGLE) }
        private val double = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, DOUBLE) }
        private val red = lifetime.acquire { context.createRgbaTexture(1, 1, byteArrayOf(-1, 0, 0, -1)) }
        private val blue = lifetime.acquire { context.createRgbaTexture(1, 1, byteArrayOf(0, 0, -1, -1)) }
        private val green = lifetime.acquire { context.createRgbaTexture(1, 1, byteArrayOf(0, -1, 0, -1)) }
        private val mesh = Mesh(lifetime.acquire { VulkanDrawChecks.fullscreenTriangle() })
        private val section = MeshSection(0, mesh.count)

        init {
            double.setUniform("detailImage", 1)
        }

        fun render() {
            context.beginFrame()
            try {
                context.beginScopedPass().use {
                    context.disableDepthTest()
                    context.disableCull()
                    context.bindTexture(red)
                    context.bindTexture(green, 1)
                    val metrics = application.window.metrics
                    for (band in 0 until BANDS) {
                        if (band == BANDS / 2) context.bindTexture(blue)
                        val left = band * metrics.framebufferWidth / BANDS
                        val right = (band + 1) * metrics.framebufferWidth / BANDS
                        context.setScissor(PixelRect(left, 0, right - left, metrics.framebufferHeight))
                        val program = if (band % 2 == 0) single else double
                        program.bind()
                        context.drawer.draw(mesh, section)
                    }
                }
            } finally {
                context.endFrame()
            }
        }
    }
}
