package arc.gltest

import korlibs.math.geom.Matrix3
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector2F
import korlibs.math.geom.Vector3F
import korlibs.math.geom.Vector4F
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

private const val COUNT_UNIFORM = "count"

/** A uniform belongs to its linked program, even when a host is drawing with another program. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class ProgramUniformTest {

    private val basis = floatArrayOf(1f, 0f, 1f, 0f, 1f, 1f, 1f, 0f, 0f)
    private val transform = FloatArray(16) { it.toFloat() }

    @Test
    fun updatesInactiveReceiver() = withPbuffer {
        val receiver = program()
        val host = program()
        try {
            host.bind()
            val foreground = currentProgram()
            receiver.bind()
            val background = currentProgram()
            // Deliberately do not update Arc's cached shader: the host may also draw directly.
            NativeGl.glUseProgram(foreground)
            writeValues(receiver)
            assertEquals(foreground, currentProgram())
            verifyValues(background)
            assertEquals(0, integer(foreground, COUNT_UNIFORM))
            assertValues(foreground, "tint", floatArrayOf(0f, 0f, 0f, 0f))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            host.cleanup()
            receiver.cleanup()
        }
    }

    @Test
    fun updatesWithoutBoundProgram() = withPbuffer {
        val receiver = program()
        try {
            receiver.bind()
            val background = currentProgram()
            receiver.unbind()
            receiver.setUniform("gain", 1f)
            receiver.setUniform("unused", 2f)
            assertEquals(0, currentProgram())
            assertValues(background, "gain", floatArrayOf(1f))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            receiver.cleanup()
        }
    }

    private fun program(): NativeShader {
        val shader = NativeShader(
            shaderProfile + "void main() { gl_Position = vec4(0.0, 0.0, 0.0, 1.0); }",
            shaderProfile + """
                uniform bool enabled;
                uniform int count;
                uniform float gain;
                uniform vec2 shift;
                uniform vec3 light;
                uniform vec4 tint;
                uniform mat3 basis;
                uniform mat4 world;
                out vec4 color;
                void main() { color = world * (tint + vec4(basis * (light + vec3(shift, gain)), float(enabled ? count : 0))); }
            """.trimIndent(),
            testShaderSettings,
        )
        shader.compileShaders()
        return shader
    }

    private fun writeValues(shader: NativeShader) {
        shader.setUniform("enabled", true)
        shader.setUniform(COUNT_UNIFORM, 3)
        shader.setUniform("gain", 2f)
        shader.setUniform("shift", Vector2F(1f, 2f))
        shader.setUniform("light", Vector3F(2f, 1f, 0f))
        shader.setUniform("tint", Vector4F(1f, 2f, 0f, 1f))
        shader.setUniform("basis", Matrix3.fromColumns(Vector3F(1f, 0f, 1f), Vector3F(0f, 1f, 1f), Vector3F(1f, 0f, 0f)))
        shader.setUniform("world", Matrix4.fromColumns(transform))
    }

    private fun verifyValues(program: Int) {
        assertEquals(1, integer(program, "enabled"))
        assertEquals(3, integer(program, COUNT_UNIFORM))
        assertValues(program, "gain", floatArrayOf(2f))
        assertValues(program, "shift", floatArrayOf(1f, 2f))
        assertValues(program, "light", floatArrayOf(2f, 1f, 0f))
        assertValues(program, "tint", floatArrayOf(1f, 2f, 0f, 1f))
        assertValues(program, "basis", basis)
        assertValues(program, "world", transform)
    }

    private fun currentProgram() = NativeGl.glGetInteger(NativeGl.GL_CURRENT_PROGRAM)

    private fun integer(program: Int, name: String) = NativeGl.glGetUniformi(program, NativeGl.glGetUniformLocation(program, name))

    private fun assertValues(program: Int, name: String, expected: FloatArray) {
        val actual = FloatArray(expected.size)
        NativeGl.glGetUniformfv(program, NativeGl.glGetUniformLocation(program, name), actual)
        assertArrayEquals(expected, actual, 0f, name)
    }
}
