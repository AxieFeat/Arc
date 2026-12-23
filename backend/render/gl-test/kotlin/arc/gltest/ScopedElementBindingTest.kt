package arc.gltest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class ScopedElementBindingTest {

    @Test
    fun restoresEmptyDefaultArray() = withPassContext {
        val buffer = NativeGl.glGenBuffers()
        val alternate = NativeGl.glGenVertexArrays()
        val target = NativeGl.GL_ELEMENT_ARRAY_BUFFER
        try {
            NativeGl.glBindVertexArray(0)
            NativeGl.glBindBuffer(target, buffer)
            val bindError = NativeGl.glGetError()
            val mutable = bindError == NativeGl.GL_NO_ERROR
            if (mutable) {
                assertEquals(buffer, NativeGl.glGetInteger(NativeGl.GL_ELEMENT_ARRAY_BUFFER_BINDING))
                NativeGl.glBindBuffer(target, 0)
            } else {
                // Strict desktop core drivers can reject writes to VAO zero, but GLES cannot.
                assertFalse(EMBEDDED)
                assertEquals(NativeGl.GL_INVALID_OPERATION, bindError)
            }
            NativeContext.beginScopedPass(emptySet()).use {
                if (mutable) NativeGl.glBindBuffer(target, buffer)
                NativeGl.glBindVertexArray(alternate)
                NativeGl.glBindBuffer(target, buffer)
            }
            assertEquals(0, NativeGl.glGetInteger(NativeGl.GL_VERTEX_ARRAY_BINDING))
            assertEquals(0, NativeGl.glGetInteger(NativeGl.GL_ELEMENT_ARRAY_BUFFER_BINDING))
            NativeGl.glBindVertexArray(alternate)
            assertEquals(buffer, NativeGl.glGetInteger(NativeGl.GL_ELEMENT_ARRAY_BUFFER_BINDING))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glDeleteBuffers(buffer)
            NativeGl.glDeleteVertexArrays(alternate)
        }
    }
}
