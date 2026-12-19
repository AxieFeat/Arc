package arc.vk

import arc.vk.shader.VulkanShaderSource
import arc.vk.util.VkUtils.asLimit
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class VulkanShaderSourceTest {

    @Test
    fun sharedUniformLayout() {
        val source = VulkanShaderSource(
            """
                #version 410
                uniform float scale;
                uniform mat3 normal;
                // uniform vec2 ignored;
                out vec2 uv;
                out vec4 color;
                void main() {}
            """,
            """
                #version 300 es
                uniform float scale;
                uniform vec3 light;
                uniform sampler2D diffuse;
                layout(std140) uniform Lights { vec4 lights[2]; };
                in vec4 color;
                in vec2 uv;
                void main() {}
            """,
            128
        )

        assertEquals(80, source.size)
        assertTrue(source.push)
        assertEquals(16, source.members.getValue("normal").offset)
        assertEquals(64, source.members.getValue("light").offset)
        assertEquals(0, source.samplers["diffuse"])
        assertEquals(1, source.blocks["Lights"])
        assertTrue(source.fragmentCode.contains("layout(location = 1) in vec4 color"))
        assertFalse(source.vertexCode.contains("ignored"))
    }

    @Test
    fun mixedVaryingLocations() {
        val source = VulkanShaderSource(
            "out vec2 uv; layout(location=0) out vec4 color; out mat3 basis; out vec3 normal;",
            "in vec3 normal; in vec4 color; layout(location = 1) in vec2 uv; in mat3 basis;",
            128
        )

        assertTrue(source.vertexCode.contains("layout(location = 1) out vec2 uv"))
        assertTrue(source.fragmentCode.contains("layout(location = 0) in vec4 color"))
        assertTrue(source.vertexCode.contains("layout(location = 2) out mat3 basis"))
        assertTrue(source.fragmentCode.contains("layout(location = 5) in vec3 normal"))
    }

    @Test
    fun unsignedShaderLimits() {
        assertEquals(128, 128.asLimit())
        assertEquals(Int.MAX_VALUE, UInt.MAX_VALUE.toInt().asLimit())
    }

    @Test
    fun dynamicUniformLayout() {
        val fragment = "uniform float t;"
        val source = VulkanShaderSource("uniform mat4 a; uniform mat4 b;", fragment, 128)
        assertTrue(source.dynamic)
        assertEquals(144, source.size)
        assertThrows(IllegalArgumentException::class.java) {
            VulkanShaderSource("uniform int t;", fragment, 128)
        }
        assertThrows(IllegalArgumentException::class.java) {
            VulkanShaderSource("uniform sampler2D t;", fragment, 128)
        }
    }
}
