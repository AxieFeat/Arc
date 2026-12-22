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
    fun uploadsRemainingBytesAndPreservesUnwrittenRange() = withPbuffer {
        val buffer = NativeUniformBuffer(8)
        val host = NativeGl.glGenBuffers()
        try {
            NativeGl.glBindBuffer(NativeGl.GL_UNIFORM_BUFFER, host)
            val source = ByteBuffer.allocateDirect(10)
            source.put(byteArrayOf(9, 1, 2, 3, 4, 5, 6, 7, 8, 9)).position(1).limit(9)
            buffer.update(DirectJvmBuffer(source))
            assertEquals(1, source.position())
            assertEquals(9, source.limit())
            val patch = ByteBuffer.wrap(byteArrayOf(99, 11, 12, 99)).position(1).limit(3)
            buffer.update(HeapJvmBuffer(patch))
            assertEquals(1, patch.position())
            assertEquals(3, patch.limit())
            buffer.update(3, 3) { writeByte(21) }
            buffer.update(8, 0) { assertEquals(0, remaining()) }
            assertThrows(IllegalArgumentException::class.java) { buffer.update(8, 1) {} }
            assertEquals(host, NativeGl.glGetInteger(NativeGl.GL_UNIFORM_BUFFER_BINDING))
            assertArrayEquals(byteArrayOf(11, 12, 3, 21, 5, 6, 7, 8), contents(buffer))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            buffer.cleanup()
            NativeGl.glDeleteBuffers(host)
        }
    }

    @Test
    fun failingWriterDoesNotPublishPartialDataAndBufferCanBeReused() = withPbuffer {
        val buffer = NativeUniformBuffer(4)
        try {
            buffer.update(4) { repeat(4) { writeByte(1) } }
            assertThrows(IllegalStateException::class.java) {
                buffer.update(2, 2) {
                    writeByte(99)
                    error("Abort this upload")
                }
            }
            buffer.update(1, 1) {
                assertThrows(IllegalStateException::class.java) { buffer.cleanup() }
                assertThrows(IllegalStateException::class.java) { buffer.update(4) {} }
                writeByte(5)
            }
            assertArrayEquals(byteArrayOf(1, 5, 1, 1), contents(buffer))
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
