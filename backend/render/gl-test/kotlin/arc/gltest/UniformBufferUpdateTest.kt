package arc.gltest

import com.ditchoom.buffer.DirectJvmBuffer
import com.ditchoom.buffer.HeapJvmBuffer
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.nio.ByteBuffer

/** Direct and heap callers expose only their remaining bytes. Writer bounds are byte ranges. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class UniformBufferUpdateTest {

    @Test
    fun updatesOnlyRemainingBytes() = withPbuffer {
        val buffer = NativeUniformBuffer(8)
        val host = NativeGl.glGenBuffers()
        try {
            NativeGl.glBindBuffer(NativeGl.GL_UNIFORM_BUFFER, host)
            val guardedPayload = byteArrayOf(9, 1, 2, 3, 4, 5, 6, 7, 8, 9)
            val source = ByteBuffer.allocateDirect(guardedPayload.size)
            source.put(guardedPayload).position(1).limit(guardedPayload.lastIndex)
            buffer.update(DirectJvmBuffer(source))
            assertEquals(1, source.position())
            assertEquals(guardedPayload.lastIndex, source.limit())
            val patch = ByteBuffer.wrap(byteArrayOf(99, 11, 12, 99)).position(1).limit(3)
            buffer.update(HeapJvmBuffer(patch))
            assertEquals(1, patch.position())
            assertEquals(3, patch.limit())
            val replacement: Byte = 21
            buffer.update(3, 3) { writeByte(replacement) }
            buffer.update(8, 0) { assertEquals(0, remaining()) }
            assertThrows(IllegalArgumentException::class.java) { buffer.update(8, 1) {} }
            assertEquals(host, NativeGl.glGetInteger(NativeGl.GL_UNIFORM_BUFFER_BINDING))
            val expected = byteArrayOf(11, 12, 3, replacement, 5, 6, 7, 8)
            assertArrayEquals(expected, contents(buffer))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            buffer.cleanup()
            NativeGl.glDeleteBuffers(host)
        }
    }

    @Test
    fun writerFailureKeepsOldData() = withPbuffer {
        val buffer = NativeUniformBuffer(4)
        try {
            buffer.update(4) { repeat(4) { writeByte(1) } }
            assertThrows(IllegalStateException::class.java) {
                buffer.update(2, 2) {
                    writeByte(99)
                    error("Abort this upload")
                }
            }
            val replacement: Byte = 5
            buffer.update(1, 1) {
                assertThrows(IllegalStateException::class.java) { buffer.cleanup() }
                assertThrows(IllegalStateException::class.java) { buffer.update(4) {} }
                writeByte(replacement)
            }
            val expected = byteArrayOf(1, replacement, 1, 1)
            assertArrayEquals(expected, contents(buffer))
        } finally {
            buffer.cleanup()
        }
    }

    private fun contents(buffer: NativeUniformBuffer): ByteArray {
        val previous = NativeGl.glGetInteger(NativeGl.GL_UNIFORM_BUFFER_BINDING)
        buffer.bind()
        try {
            val mapped = checkNotNull(NativeGl.glMapBufferRange(NativeGl.GL_UNIFORM_BUFFER, 0, buffer.size.toLong(), NativeGl.GL_MAP_READ_BIT))
            return try {
                ByteArray(buffer.size).also { mapped.get(it) }
            } finally {
                assertTrue(NativeGl.glUnmapBuffer(NativeGl.GL_UNIFORM_BUFFER))
            }
        } finally {
            NativeGl.glBindBuffer(NativeGl.GL_UNIFORM_BUFFER, previous)
        }
    }
}
