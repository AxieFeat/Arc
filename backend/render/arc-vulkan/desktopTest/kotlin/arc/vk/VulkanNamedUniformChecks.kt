package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.PixelRect
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.shader.ShaderInstance
import korlibs.math.geom.Matrix3
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector2F
import korlibs.math.geom.Vector3F
import korlibs.math.geom.Vector4F
import org.junit.jupiter.api.Assertions.assertEquals

/** Exercise all eight setters at std140 boundaries and recycle both in-flight frames. */
@Suppress("MagicNumber") // Each input selects a known color in the readback fixture.
internal object VulkanNamedUniformChecks {

    private const val BANDS = 11
    private const val REPEATS = 4
    private const val VERTEX = """
        layout(location = 0) in vec3 position;
        void main() { gl_Position = vec4(position, 1.0); }
    """
    private const val COLORS = """
        uniform bool flag;
        uniform int indexValue;
        uniform float scalar;
        uniform vec2 pairValue;
        uniform vec3 tripleValue;
        uniform vec4 fourValue;
        uniform mat3 normalValue;
        uniform mat4 modelValue;
        out vec4 color;
        void main() {
            int value = int(flag) + indexValue + int(scalar + pairValue.y + tripleValue.z + fourValue.w + normalValue[2][1] + modelValue[3][2]);
            color = vec4(float(value & 1), float((value >> 1) & 1), float((value >> 2) & 1), 1.0);
        }
    """

    fun verifyDynamic(application: Application) {
        val limit = VkApplication.physicalDevice.limits.maxPushConstantsSize()
        val padding = (0..limit / 64).joinToString("\n") { "uniform mat4 padding$it;" }
        DriverLifetime().use { lifetime ->
            val shader = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, padding + COLORS) }
            val mesh = Mesh(lifetime.acquire { VulkanDrawChecks.fullscreenTriangle() })
            repeat(3) {
                renderBands(application, shader, mesh)
                verifyBands(application)
            }
        }
    }

    private fun renderBands(application: Application, shader: ShaderInstance, mesh: Mesh) {
        val context = application.renderContext
        val section = MeshSection(0, mesh.count)
        context.beginFrame()
        try {
            context.beginScopedPass().use {
                context.disableDepthTest()
                context.disableCull()
                shader.bind()
                val width = application.window.metrics.framebufferWidth / BANDS
                val height = application.window.metrics.framebufferHeight
                for (band in 0 until BANDS) {
                    context.setScissor(PixelRect(band * width, 0, width, height))
                    val values = BandValues(band)
                    repeat(REPEATS) {
                        values.apply(shader)
                        context.drawer.draw(mesh, section)
                    }
                }
            }
        } finally {
            context.endFrame()
        }
    }

    private fun verifyBands(application: Application) {
        val result = application.captureFrame()
        val expected = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 1, 29, 0)
        val width = result.width / BANDS
        expected.forEachIndexed { index, bits ->
            val red = if (bits and 1 != 0) 0xFF0000 else 0
            val green = if (bits and 2 != 0) 0xFF00 else 0
            val blue = if (bits and 4 != 0) 0xFF else 0
            assertEquals(0xFF000000.toInt() or red or green or blue, result.argb(index * width + width / 2, result.height / 2))
        }
    }

    private class BandValues(private val band: Int) {

        private val pair = Vector2F(0f, number(4))
        private val triple = Vector3F(0f, 0f, number(5))
        private val four = Vector4F(0f, 0f, 0f, number(6))
        private val normal = Matrix3.fromRows(0f, 0f, 0f, 0f, 0f, number(7), 0f, 0f, 0f)
        private val model = Matrix4.fromRows(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, number(8, 1), 0f, 0f, 0f, 0f)

        private fun number(slot: Int, value: Int = slot): Float = if (band == slot || band == 9) value.toFloat() else 0f

        fun apply(shader: ShaderInstance) {
            shader.setUniform("flag", number(1) != 0f)
            shader.setUniform("indexValue", number(2).toInt())
            shader.setUniform("scalar", number(3))
            shader.setUniform("pairValue", pair)
            shader.setUniform("tripleValue", triple)
            shader.setUniform("fourValue", four)
            shader.setUniform("normalValue", normal)
            shader.setUniform("modelValue", model)
        }
    }
}
