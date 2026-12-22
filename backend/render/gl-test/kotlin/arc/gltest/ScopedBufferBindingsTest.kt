package arc.gltest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

/** A third-party caller can replace any indexed uniform binding, not only those Arc initially used. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class ScopedBufferBindingsTest {

    @Test
    fun restoresNestedUniformBindings() = withPassContext {
        val target = NativeGl.GL_UNIFORM_BUFFER
        val alignment = NativeGl.glGetInteger(NativeGl.GL_UNIFORM_BUFFER_OFFSET_ALIGNMENT).toLong()
        val last = NativeGl.glGetInteger(NativeGl.GL_MAX_UNIFORM_BUFFER_BINDINGS) - 1
        val host = NativeGl.glGenBuffers()
        val transient = NativeGl.glGenBuffers()
        try {
            for (buffer in intArrayOf(host, transient)) {
                NativeGl.glBindBuffer(target, buffer)
                NativeGl.glBufferData(target, 4 * alignment + 16, NativeGl.GL_STATIC_DRAW)
            }
            NativeGl.glBindBufferBase(target, 0, host)
            NativeGl.glBindBufferRange(target, 2, host, alignment, 16)
            NativeGl.glBindBuffer(target, transient)
            val original = snapshot(last)
            NativeContext.beginScopedPass(emptySet()).use {
                NativeGl.glBindBufferBase(target, 0, 0)
                NativeGl.glBindBufferRange(target, last, transient, 2 * alignment, 8)
                NativeGl.glBindBuffer(target, host)
                val inner = snapshot(last)
                NativeContext.beginScopedPass(emptySet()).use {
                    NativeGl.glBindBufferBase(target, 2, transient)
                    NativeGl.glBindBufferBase(target, last, 0)
                    NativeGl.glBindBuffer(target, 0)
                }
                assertEquals(inner, snapshot(last))
            }
            assertEquals(original, snapshot(last))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glDeleteBuffers(transient)
            NativeGl.glDeleteBuffers(host)
        }
    }

    private fun snapshot(last: Int): List<Long> = buildList {
        add(NativeGl.glGetInteger(NativeGl.GL_UNIFORM_BUFFER_BINDING).toLong())
        for (slot in intArrayOf(0, 2, last)) {
            add(NativeGl.glGetIntegeri(NativeGl.GL_UNIFORM_BUFFER_BINDING, slot).toLong())
            add(NativeGl.glGetInteger64i(NativeGl.GL_UNIFORM_BUFFER_START, slot))
            add(NativeGl.glGetInteger64i(NativeGl.GL_UNIFORM_BUFFER_SIZE, slot))
        }
    }
}
