package arc.gltest

import arc.graphics.EmptyShaderInstance
import arc.shader.AbstractUniformProvider
import arc.shader.ShaderInstance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

/** The context tracks actual published binds, not merely the last requested program. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class ShaderTransactionTest {

    @Test
    fun keepsShaderOnEarlyRejection() = withPbuffer {
        val previous = shader().also { it.compileShaders() }
        val next = shader()
        val block = NativeUniformBuffer(16)
        try {
            NativeContext.bindShader(previous)
            val name = currentProgram()
            assertRejected(next, previous, name)
            next.compileShaders()
            next.uploadUniformBuffer("Values", block)
            block.cleanup()
            assertRejected(next, previous, name)
            next.cleanup()
            assertRejected(next, previous, name)
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            block.cleanup()
            next.cleanup()
            previous.cleanup()
        }
    }

    @Test
    fun keepsLateProviderBinding() = withPbuffer {
        val previous = shader().also { it.compileShaders() }
        val next = shader().also { it.compileShaders() }
        try {
            next.bind()
            val name = currentProgram()
            previous.bind()
            var calls = 0
            next.addProvider(onProvide {
                ++calls
                assertSame(next, NativeContext.shader)
                throw IllegalArgumentException("provider")
            })
            assertThrows(IllegalArgumentException::class.java) { NativeContext.bindShader(next) }
            assertEquals(1, calls)
            assertSame(next, NativeContext.shader)
            assertEquals(name, currentProgram())
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            previous.cleanup()
            next.cleanup()
        }
    }

    @Test
    fun preservesNestedSelection() = withPbuffer {
        val first = shader().also { it.compileShaders() }
        val second = shader().also { it.compileShaders() }
        try {
            NativeContext.bindShader(first)
            val name = currentProgram()
            second.addProvider(onProvide { NativeContext.bindShader(first) })
            NativeContext.bindShader(second)
            assertSame(first, NativeContext.shader)
            assertEquals(name, currentProgram())
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            second.cleanup()
            first.cleanup()
        }
    }

    @Test
    fun emptyUnbindsOnlyOwnedShader() = withPbuffer {
        val owned = shader().also { it.compileShaders() }
        val host = shader().also { it.compileShaders() }
        try {
            host.bind()
            val external = currentProgram()
            owned.bind()
            NativeContext.bindShader(EmptyShaderInstance)
            assertSame(EmptyShaderInstance, NativeContext.shader)
            assertEquals(0, currentProgram())
            owned.bind()
            NativeGl.glUseProgram(external)
            NativeContext.bindShader(EmptyShaderInstance)
            NativeContext.bindShader(EmptyShaderInstance)
            assertSame(EmptyShaderInstance, NativeContext.shader)
            assertEquals(external, currentProgram())
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            host.cleanup()
            owned.cleanup()
        }
    }

    @Test
    fun tracksCustomShaderOnSuccess() = withPbuffer {
        val owned = shader().also { it.compileShaders() }
        try {
            owned.bind()
            val name = currentProgram()
            owned.unbind()
            val custom = object : ShaderInstance by EmptyShaderInstance {

                override fun bind() {
                    assertSame(EmptyShaderInstance, NativeContext.shader)
                    NativeGl.glUseProgram(name)
                }

                override fun unbind() {
                    NativeGl.glUseProgram(0)
                }
            }
            NativeContext.bindShader(custom)
            assertSame(custom, NativeContext.shader)
            assertEquals(name, currentProgram())
            NativeContext.bindShader(EmptyShaderInstance)
            assertSame(EmptyShaderInstance, NativeContext.shader)
            assertEquals(0, currentProgram())
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            owned.cleanup()
        }
    }

    @Test
    fun dropsCrossGenerationCallback() = withPbuffer {
        val moving = object : ShaderInstance by shader() {

            override fun bind() {
                // Host integrations replace the capabilities object when adopting a new context.
                installCapabilities()
            }
        }
        val previous = NativeContext.resourceGeneration
        NativeContext.bindShader(moving)
        assertNotEquals(previous, NativeContext.resourceGeneration)
        assertSame(EmptyShaderInstance, NativeContext.shader)
        assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
    }

    private fun assertRejected(next: NativeShader, previous: NativeShader, name: Int) {
        assertThrows(IllegalStateException::class.java) { NativeContext.bindShader(next) }
        assertSame(previous, NativeContext.shader)
        assertEquals(name, currentProgram())
    }

    private fun onProvide(block: () -> Unit) = object : AbstractUniformProvider() {

        override fun provide(shader: ShaderInstance) {
            block()
        }
    }

    private fun shader() = NativeShader(
        shaderProfile + "void main() { gl_Position = vec4(0.0, 0.0, 0.0, 1.0); }",
        shaderProfile + "layout(std140) uniform Values { vec4 value; }; out vec4 color; void main() { color = value; }",
        testShaderSettings,
    )

    private fun currentProgram() = NativeGl.glGetInteger(NativeGl.GL_CURRENT_PROGRAM)
}
