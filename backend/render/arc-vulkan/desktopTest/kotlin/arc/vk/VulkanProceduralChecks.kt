package arc.vk

import arc.Application
import arc.graphics.SurfaceData
import arc.graphics.SurfaceStages
import org.junit.jupiter.api.Assertions.assertEquals

/** Exercise the Vulkan 1.2 compiler profile through its native compute producer and fragment consumer. */
internal object VulkanProceduralChecks {

    private const val MASK = 0x0000FF00
    private const val VERTEX = """
        #version 450
        const vec2 points[] = vec2[](vec2(-1, -1), vec2(3, -1), vec2(-1, 3));
        void main() { gl_Position = vec4(points[gl_VertexIndex], 0, 1); }
    """
    private const val FRAGMENT = """
        #version 450
        layout(std430, binding = 0) readonly buffer Words { uint word; };
        layout(std430, binding = 1) readonly buffer Palette { uint mask; };
        layout(location = 0) out vec4 color;
        void main() { color = unpackUnorm4x8(word ^ mask); }
    """
    private const val KERNEL = """
        #version 450
        layout(local_size_x = 1) in;
        layout(std430, binding = 0) writeonly buffer Words { uint word; };
        layout(push_constant) uniform Params { uint inputWord; };
        void main() { word = inputWord; }
    """

    fun verify(application: Application) {
        val context = application.renderContext
        if (!context.capabilities.stages.procedural) return
        val data = SurfaceData(KERNEL.trimIndent(), 1, 1, listOf(intArrayOf(MASK)), parameterWords = 1)
        val stages = SurfaceStages(FRAGMENT.trimIndent(), vertex = VERTEX.trimIndent())
        context.device.createSurfaceProgram(stages, data).use { surface ->
            val red = 0xFFFF0000.toInt()
            val blue = 0xFF0000FF.toInt()
            val encoded = intArrayOf(blue xor MASK, red xor MASK)
            val expected = intArrayOf(red, blue)
            encoded.forEachIndexed { index, word ->
                context.beginFrame()
                try {
                    context.beginScopedPass().use {
                        context.disableDepthTest()
                        context.disableCull()
                        surface.update(intArrayOf(word))
                        surface.draw(1)
                    }
                } finally {
                    context.endFrame()
                }
                val image = application.captureFrame()
                assertEquals(expected[index], image.argb(image.width / 2, image.height / 2))
            }
        }
    }
}
