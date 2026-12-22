package arc.gltest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

/** Exercise binding fallbacks even on machines where native program-uniform entry points are available. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class LegacyUniformTest {

    @Test
    fun restoresFeedbackAfterFailure() = withPbuffer {
        val host = feedbackProgram()
        val target = feedbackProgram()
        val buffer = NativeGl.glGenBuffers()
        try {
            NativeGl.glUseProgram(host)
            NativeGl.glBindBuffer(NativeGl.GL_TRANSFORM_FEEDBACK_BUFFER, buffer)
            NativeGl.glBufferData(NativeGl.GL_TRANSFORM_FEEDBACK_BUFFER, 16L, NativeGl.GL_STREAM_DRAW)
            NativeGl.glBindBufferBase(NativeGl.GL_TRANSFORM_FEEDBACK_BUFFER, 0, buffer)
            FeedbackGl.glBeginTransformFeedback(NativeGl.GL_POINTS)
            try {
                assertThrows(IllegalArgumentException::class.java) {
                    withLegacyUniform(target) {
                        assertEquals(target, currentProgram())
                        assertTrue(NativeGl.glGetBoolean(FEEDBACK_PAUSED))
                        throw IllegalArgumentException("writer")
                    }
                }
                assertEquals(host, currentProgram())
                assertTrue(NativeGl.glGetBoolean(FEEDBACK_ACTIVE))
                assertFalse(NativeGl.glGetBoolean(FEEDBACK_PAUSED))
                FeedbackGl.glPauseTransformFeedback()
                withLegacyUniform(target) { assertEquals(target, currentProgram()) }
                assertTrue(NativeGl.glGetBoolean(FEEDBACK_PAUSED))
            } finally {
                FeedbackGl.glEndTransformFeedback()
            }
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            NativeGl.glDeleteProgram(target)
            NativeGl.glDeleteProgram(host)
            NativeGl.glDeleteBuffers(buffer)
        }
    }

    @Test
    fun preservesRetiringHostProgram() = withPbuffer {
        val host = feedbackProgram()
        val target = feedbackProgram()
        try {
            NativeGl.glUseProgram(host)
            NativeGl.glDeleteProgram(host)
            assertThrows(IllegalStateException::class.java) {
                withLegacyUniform(target) { throw AssertionError("A retiring host program must not be unbound") }
            }
            assertEquals(host, currentProgram())
            assertTrue(NativeGl.glIsProgram(host))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            if (NativeGl.glIsProgram(host)) NativeGl.glDeleteProgram(host)
            NativeGl.glDeleteProgram(target)
        }
    }

    @Test
    fun keepsFailedRelinkExecutable() = withPbuffer {
        val host = feedbackProgram()
        val target = feedbackProgram()
        val broken = NativeGl.glCreateShader(NativeGl.GL_VERTEX_SHADER)
        try {
            NativeGl.glUseProgram(host)
            // An uncompiled shader makes relinking fail. The old executable still draws only while bound.
            NativeGl.glAttachShader(host, broken)
            NativeGl.glLinkProgram(host)
            assertEquals(0, NativeGl.glGetProgrami(host, NativeGl.GL_LINK_STATUS))
            assertThrows(IllegalStateException::class.java) {
                withLegacyUniform(target) { throw AssertionError("The host would lose its running executable") }
            }
            assertEquals(host, currentProgram())
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glUseProgram(0)
            NativeGl.glDeleteShader(broken)
            NativeGl.glDeleteProgram(host)
            NativeGl.glDeleteProgram(target)
        }
    }

    private fun currentProgram() = NativeGl.glGetInteger(NativeGl.GL_CURRENT_PROGRAM)
}
