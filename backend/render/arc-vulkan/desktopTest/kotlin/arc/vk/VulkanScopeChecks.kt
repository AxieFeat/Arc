package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.PixelRect
import arc.graphics.TextureSampling
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import org.junit.jupiter.api.Assertions.assertEquals

/** Nested texture and sampler overrides must return to the outer values without touching unrelated units. */
internal object VulkanScopeChecks {

    private const val FRAMES = 3
    private const val CYCLES = 8
    private const val UNITS = 16
    private const val UNIT = 1
    private const val GREEN = 0xFF00FF00.toInt()
    private const val BLUE = 0xFF0000FF.toInt()
    private const val YELLOW = 0xFFFFFF00.toInt()
    private const val VERTEX = """
        in vec3 position;
        void main() { gl_Position = vec4(position, 1.0); }
    """
    private const val FRAGMENT = """
        uniform sampler2D palette;
        out vec4 color;
        void main() {
            vec3 channels = texture(palette, vec2(0.5)).rgb;
            color = vec4(step(vec3(0.25), channels), 1.0);
        }
    """
    private val selected = setOf(UNIT)
    private val colors = intArrayOf(GREEN, GREEN, BLUE, YELLOW, GREEN, BLUE, GREEN, GREEN)

    fun verify(application: Application) {
        DriverLifetime().use { lifetime ->
            val recording = Recording(application, lifetime)
            repeat(FRAMES) {
                recording.render()
                val image = application.captureFrame()
                val bands = CYCLES * colors.size
                repeat(bands) { band ->
                    assertEquals(colors[band % colors.size], image.argb((2 * band + 1) * image.width / (2 * bands), image.height / 2))
                }
            }
        }
    }

    private class Recording(private val application: Application, lifetime: DriverLifetime) {

        private val context = application.renderContext
        private val shader = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, FRAGMENT) }
        private val mesh = Mesh(lifetime.acquire { VulkanDrawChecks.fullscreenTriangle() })
        private val section = MeshSection(0, mesh.count)
        private val striped = lifetime.acquire { context.createRgbaTexture(2, 1, byteArrayOf(-1, 0, 0, -1, 0, -1, 0, -1)) }
        private val blue = lifetime.acquire { context.createRgbaTexture(1, 1, byteArrayOf(0, 0, -1, -1)) }
        private val nearest = lifetime.acquire { context.createSampler(TextureSampling.NEAREST) }
        private val linear = lifetime.acquire { context.createSampler(TextureSampling.LINEAR) }
        private var band = 0

        init {
            shader.setUniform("palette", UNIT)
        }

        fun render() {
            context.beginFrame()
            try {
                context.beginScopedPass().use {
                    context.disableDepthTest()
                    context.disableCull()
                    shader.bind()
                    for (unit in 0 until minOf(UNITS, context.capabilities.maxTextureUnits)) {
                        context.bindTexture(striped, unit)
                        context.bindSampler(nearest, unit)
                    }
                    renderCycles()
                }
            } finally {
                context.endFrame()
            }
        }

        private fun renderCycles() {
            band = 0
            repeat(CYCLES) {
                context.beginScopedPass(selected).use {
                    draw()
                    context.bindTexture(striped, UNIT)
                    context.bindSampler(nearest, UNIT)
                    draw()
                    context.bindTexture(blue, UNIT)
                    draw()
                    renderNested()
                    draw()
                    context.bindTexture(null, UNIT)
                }
                draw()
                context.beginScopedPass(emptySet()).use { draw() }
            }
        }

        private fun renderNested() {
            context.beginScopedPass(selected).use {
                context.bindTexture(null, UNIT)
                context.bindTexture(striped, UNIT)
                context.bindSampler(linear, UNIT)
                context.bindSampler(null, UNIT) // A samplerless regular texture falls back to linear filtering.
                draw()
                context.bindTexture(blue, UNIT)
                context.bindTexture(striped, UNIT)
                context.bindSampler(nearest, UNIT)
                draw()
            }
        }

        private fun draw() {
            val metrics = application.window.metrics
            val bands = CYCLES * colors.size
            val left = band * metrics.framebufferWidth / bands
            val right = ++band * metrics.framebufferWidth / bands
            context.setScissor(PixelRect(left, 0, right - left, metrics.framebufferHeight))
            context.drawer.draw(mesh, section)
        }
    }
}
