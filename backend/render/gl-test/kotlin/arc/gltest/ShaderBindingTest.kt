package arc.gltest

import arc.graphics.EmptyShaderInstance
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class ShaderBindingTest {

    @Test
    fun staleUnbindKeepsReplacement() = withPbuffer {
        val retired = shader()
        val live = shader()
        try {
            retired.bind()
            val oldName = currentProgram()
            live.bind()
            val name = currentProgram()
            retired.unbind()
            assertEquals(name, currentProgram())
            assertSame(live, NativeContext.shader)
            retired.cleanup()
            assertFalse(NativeGl.glIsProgram(oldName))
            retired.unbind()
            retired.cleanup()
            assertEquals(name, currentProgram())
            assertSame(live, NativeContext.shader)
            assertTrue(NativeGl.glIsProgram(name))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            retired.cleanup()
            live.cleanup()
        }
    }

    @Test
    fun cleanupReleasesBoundProgram() = withPbuffer {
        val live = shader()
        try {
            live.bind()
            val name = currentProgram()
            live.cleanup()
            assertEquals(0, currentProgram())
            assertSame(EmptyShaderInstance, NativeContext.shader)
            assertFalse(NativeGl.glIsProgram(name))
            assertThrows(IllegalStateException::class.java) { live.bind() }
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            live.cleanup()
        }
    }

    @Test
    fun retiresOnlyOwnedBindings() = withPbuffer {
        val live = shader()
        val other = shader()
        try {
            other.bind()
            val replacement = currentProgram()
            live.bind()
            val retired = currentProgram()
            // Raw host calls deliberately bypass Arc's tracker in both directions.
            NativeGl.glUseProgram(replacement)
            live.cleanup()
            assertEquals(replacement, currentProgram())
            assertSame(EmptyShaderInstance, NativeContext.shader)
            assertFalse(NativeGl.glIsProgram(retired))
            assertTrue(NativeGl.glIsProgram(replacement))

            live.compileShaders()
            live.bind()
            val newName = currentProgram()
            other.bind()
            NativeGl.glUseProgram(newName)
            live.unbind()
            assertEquals(0, currentProgram())
            assertSame(EmptyShaderInstance, NativeContext.shader)
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            live.cleanup()
            other.cleanup()
        }
    }

    @Test
    fun protectsActiveCapture() = withPbuffer {
        val live = shader()
        val buffer = NativeGl.glGenBuffers()
        try {
            live.bind()
            val program = currentProgram()
            linkFeedback(program)
            NativeGl.glBindBuffer(NativeGl.GL_TRANSFORM_FEEDBACK_BUFFER, buffer)
            NativeGl.glBufferData(NativeGl.GL_TRANSFORM_FEEDBACK_BUFFER, 16L, NativeGl.GL_STREAM_DRAW)
            NativeGl.glBindBufferBase(NativeGl.GL_TRANSFORM_FEEDBACK_BUFFER, 0, buffer)
            FeedbackGl.glBeginTransformFeedback(NativeGl.GL_POINTS)
            try {
                assertThrows(IllegalStateException::class.java) { live.unbind() }
                assertThrows(IllegalStateException::class.java) { NativeContext.bindShader(EmptyShaderInstance) }
                assertThrows(IllegalStateException::class.java) { live.cleanup() }
                assertEquals(program, currentProgram())
                assertSame(live, NativeContext.shader)
                assertFalse(NativeGl.glGetBoolean(FEEDBACK_PAUSED))
            } finally {
                FeedbackGl.glEndTransformFeedback()
            }
            live.cleanup()
            assertFalse(NativeGl.glIsProgram(program))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            live.cleanup()
            NativeGl.glDeleteBuffers(buffer)
        }
    }

    @Test
    fun refusesCaptureProgramSwitch() = withPbuffer {
        val capture = shader()
        val next = shader()
        val hostBlock = NativeUniformBuffer(16)
        val nextBlock = NativeUniformBuffer(16)
        val feedback = NativeGl.glGenBuffers()
        try {
            next.uploadUniformBuffer("Values", nextBlock)
            capture.bind()
            val name = currentProgram()
            linkFeedback(name)
            NativeGl.glBindBufferBase(NativeGl.GL_UNIFORM_BUFFER, 0, hostBlock.id)
            NativeGl.glBindBuffer(NativeGl.GL_TRANSFORM_FEEDBACK_BUFFER, feedback)
            NativeGl.glBufferData(NativeGl.GL_TRANSFORM_FEEDBACK_BUFFER, 16L, NativeGl.GL_STREAM_DRAW)
            NativeGl.glBindBufferBase(NativeGl.GL_TRANSFORM_FEEDBACK_BUFFER, 0, feedback)
            FeedbackGl.glBeginTransformFeedback(NativeGl.GL_POINTS)
            try {
                assertThrows(IllegalStateException::class.java) { NativeContext.bindShader(next) }
                assertSame(capture, NativeContext.shader)
                assertEquals(name, currentProgram())
                assertEquals(hostBlock.id, NativeGl.glGetIntegeri(NativeGl.GL_UNIFORM_BUFFER_BINDING, 0))
                // Re-selecting the actual capture shader is legal without issuing glUseProgram.
                NativeContext.bindShader(capture)
                assertFalse(NativeGl.glGetBoolean(FEEDBACK_PAUSED))
                assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
            } finally {
                FeedbackGl.glEndTransformFeedback()
            }
            NativeContext.bindShader(next)
            assertSame(next, NativeContext.shader)
            assertEquals(nextBlock.id, NativeGl.glGetIntegeri(NativeGl.GL_UNIFORM_BUFFER_BINDING, 0))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            capture.cleanup()
            next.cleanup()
            hostBlock.cleanup()
            nextBlock.cleanup()
            NativeGl.glDeleteBuffers(feedback)
        }
    }

    @Test
    fun skipsOldContextNames() {
        var old: NativeShader? = null
        withPbuffer {
            val live = shader()
            live.bind()
            old = live
        }
        withPbuffer {
            val prior = checkNotNull(old)
            val replacement = shader()
            try {
                replacement.bind()
                val name = currentProgram()
                assertThrows(IllegalStateException::class.java) { prior.unbind() }
                prior.cleanup()
                assertEquals(name, currentProgram())
                assertSame(replacement, NativeContext.shader)
                assertTrue(NativeGl.glIsProgram(name))
                assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
            } finally {
                NativeGl.glUseProgram(0)
                replacement.cleanup()
            }
        }
    }

    private fun shader(): NativeShader {
        val shader = NativeShader(
            shaderProfile + "void main() { gl_Position = vec4(0.0, 0.0, 0.0, 1.0); }",
            shaderProfile + "layout(std140) uniform Values { vec4 value; }; out vec4 color; void main() { color = value; }",
            testShaderSettings,
        )
        shader.compileShaders()
        return shader
    }

    private fun currentProgram() = NativeGl.glGetInteger(NativeGl.GL_CURRENT_PROGRAM)
}
