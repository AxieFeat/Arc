package arc.gltest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

/** Exercise block reflection, assignment and shader switches using linked GLSL programs. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class UniformBlocksTest {

    @Test
    fun blocksRemainDistinctAcrossShaderSwitchesAndInactiveAssignments() = withPbuffer {
        val first = program()
        val second = program()
        val left = NativeUniformBuffer(16)
        val right = NativeUniformBuffer(16)
        val host = NativeGl.glGenBuffers()
        try {
            NativeGl.glBindBuffer(NativeGl.GL_UNIFORM_BUFFER, host)
            first.uploadUniformBuffer("Left", left)
            first.uploadUniformBuffer("Right", right)
            first.bind()
            val program = NativeGl.glGetInteger(NativeGl.GL_CURRENT_PROGRAM)
            val firstPoint = binding(program, "Left")
            val secondPoint = binding(program, "Right")
            assertNotEquals(firstPoint, secondPoint)
            assertBound(firstPoint, left.id)
            assertBound(secondPoint, right.id)

            // Preparing a different shader must not disturb a draw using the active shader.
            second.uploadUniformBuffer("Left", right)
            second.uploadUniformBuffer("Right", left)
            assertBound(firstPoint, left.id)
            assertBound(secondPoint, right.id)
            second.bind()
            val changed = NativeGl.glGetInteger(NativeGl.GL_CURRENT_PROGRAM)
            assertBound(binding(changed, "Left"), right.id)
            assertBound(binding(changed, "Right"), left.id)

            first.bind()
            assertBound(firstPoint, left.id)
            assertBound(secondPoint, right.id)
            first.uploadUniformBuffer("Right", left)
            assertBound(secondPoint, left.id)
            assertEquals(host, NativeGl.glGetInteger(NativeGl.GL_UNIFORM_BUFFER_BINDING))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            first.cleanup()
            second.cleanup()
            left.cleanup()
            right.cleanup()
            NativeGl.glDeleteBuffers(host)
        }
    }

    @Test
    fun rejectsShortOrExpiredStorageWithoutRebindingARecycledName() = withPbuffer {
        val shader = program()
        val small = NativeUniformBuffer(4)
        val valid = NativeUniformBuffer(16)
        try {
            shader.uploadUniformBuffer("OptimizedAway", small)
            assertThrows(IllegalArgumentException::class.java) { shader.uploadUniformBuffer("Left", small) }
            shader.uploadUniformBuffer("Left", valid)
            valid.cleanup()
            assertThrows(IllegalStateException::class.java) { shader.bind() }
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            shader.cleanup()
            small.cleanup()
            valid.cleanup()
        }
    }

    private fun program(): NativeShader {
        val shader = NativeShader(
            shaderProfile + "void main() { gl_Position = vec4(0.0, 0.0, 0.0, 1.0); }",
            shaderProfile + """
                layout(std140) uniform Left { vec4 left; };
                layout(std140) uniform Right { vec4 right; };
                out vec4 color;
                void main() { color = left + right; }
            """.trimIndent(),
            testShaderSettings,
        )
        shader.compileShaders()
        return shader
    }

    private fun binding(program: Int, name: String): Int {
        val index = NativeGl.glGetUniformBlockIndex(program, name)
        return NativeGl.glGetActiveUniformBlocki(program, index, NativeGl.GL_UNIFORM_BLOCK_BINDING)
    }

    private fun assertBound(point: Int, id: Int) {
        assertEquals(id, NativeGl.glGetIntegeri(NativeGl.GL_UNIFORM_BUFFER_BINDING, point))
    }
}
