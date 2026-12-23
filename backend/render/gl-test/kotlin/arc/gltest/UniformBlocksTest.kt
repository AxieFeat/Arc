package arc.gltest

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.lwjgl.system.MemoryStack

private const val LEFT_BLOCK = "Left"
private const val RIGHT_BLOCK = "Right"

/** Exercise block reflection, assignment and shader switches using linked GLSL programs. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class UniformBlocksTest {

    @Test
    fun keepsBlockBindingsPerShader() = withPbuffer {
        val first = program()
        val second = program()
        val left = NativeUniformBuffer(16)
        val right = NativeUniformBuffer(16)
        val host = NativeGl.glGenBuffers()
        try {
            NativeGl.glBindBuffer(NativeGl.GL_UNIFORM_BUFFER, host)
            first.uploadUniformBuffer(LEFT_BLOCK, left)
            first.uploadUniformBuffer(RIGHT_BLOCK, right)
            first.bind()
            val program = NativeGl.glGetInteger(NativeGl.GL_CURRENT_PROGRAM)
            val firstPoint = binding(program, LEFT_BLOCK)
            val secondPoint = binding(program, RIGHT_BLOCK)
            assertNotEquals(firstPoint, secondPoint)
            assertBound(firstPoint, left.id)
            assertBound(secondPoint, right.id)

            // Preparing a different shader must not disturb a draw using the active shader.
            second.uploadUniformBuffer(LEFT_BLOCK, right)
            second.uploadUniformBuffer(RIGHT_BLOCK, left)
            assertBound(firstPoint, left.id)
            assertBound(secondPoint, right.id)
            second.bind()
            val changed = NativeGl.glGetInteger(NativeGl.GL_CURRENT_PROGRAM)
            assertBound(binding(changed, LEFT_BLOCK), right.id)
            assertBound(binding(changed, RIGHT_BLOCK), left.id)

            first.bind()
            assertBound(firstPoint, left.id)
            assertBound(secondPoint, right.id)
            first.uploadUniformBuffer(RIGHT_BLOCK, left)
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
    fun rejectsInvalidBlockStorage() = withPbuffer {
        val shader = program()
        val small = NativeUniformBuffer(4)
        val valid = NativeUniformBuffer(16)
        try {
            shader.uploadUniformBuffer("OptimizedAway", small)
            assertThrows(IllegalArgumentException::class.java) { shader.uploadUniformBuffer(LEFT_BLOCK, small) }
            shader.uploadUniformBuffer(LEFT_BLOCK, valid)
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

    @Test
    fun reflectsStd140LightRecords() = withPbuffer {
        val capacity = 128
        val stride = 32
        val shader = NativeShader(
            shaderProfile + "void main() { gl_Position = vec4(0.0, 0.0, 0.0, 1.0); }",
            shaderProfile + """
                struct Light { vec4 color; vec4 positionRadius; };
                layout(std140) uniform Lights { Light lights[$capacity]; };
                uniform int lightIndex;
                out vec4 result;
                void main() { result = lights[lightIndex].color + lights[lightIndex].positionRadius; }
            """.trimIndent(),
            testShaderSettings,
        )
        try {
            shader.compileShaders()
            shader.bind()
            val program = NativeGl.glGetInteger(NativeGl.GL_CURRENT_PROGRAM)
            val block = NativeGl.glGetUniformBlockIndex(program, "Lights")
            assertNotEquals(NativeGl.GL_INVALID_INDEX, block)
            assertEquals(capacity * stride, NativeGl.glGetActiveUniformBlocki(program, block, NativeGl.GL_UNIFORM_BLOCK_DATA_SIZE))

            MemoryStack.stackPush().use { stack ->
                val names = stack.pointers(stack.UTF8("lights[0].color"), stack.UTF8("lights[0].positionRadius"))
                val indices = IntArray(2)
                NativeGl.glGetUniformIndices(program, names, indices)
                for (index in indices) {
                    assertNotEquals(NativeGl.GL_INVALID_INDEX, index)
                }
                val offsets = IntArray(2)
                NativeGl.glGetActiveUniformsiv(program, indices, NativeGl.GL_UNIFORM_OFFSET, offsets)
                assertArrayEquals(intArrayOf(0, 16), offsets)
            }
        } finally {
            NativeGl.glUseProgram(0)
            shader.cleanup()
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
