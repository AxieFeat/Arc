package arc.gltest

import arc.ArcObjectProvider
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GraphicsBuffer
import arc.graphics.MemoryUsage
import arc.graphics.copyReadbackAddress
import com.ditchoom.buffer.DirectJvmBuffer
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.nio.ByteBuffer

/** Actual state interop for named transfers, and for contexts with only copy-target bindings. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class BufferTransfersTest {

    @Test
    fun preservesRawCopyTargets() = withPbuffer {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        val device = NativeContext.device
        val read = NativeGl.glGenBuffers()
        val write = NativeGl.glGenBuffers()
        try {
            bindHost(NativeGl.GL_COPY_READ_BUFFER, read)
            bindHost(NativeGl.GL_COPY_WRITE_BUFFER, write)
            val source = BufferDescription(BUFFER_SIZE.toLong(), setOf(BufferUsage.TRANSFER_SOURCE), MemoryUsage.STREAM)
            val target = BufferDescription(BUFFER_SIZE.toLong(), setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK)
            device.createBuffer(source).use { upload ->
                device.createBuffer(target).use { download ->
                    val bytes = ByteArray(BUFFER_SIZE) { it.toByte() }
                    sendUploads(upload, bytes)
                    // Raw host code is allowed to change both bindings between Arc calls.
                    NativeGl.glBindBuffer(NativeGl.GL_COPY_READ_BUFFER, write)
                    NativeGl.glBindBuffer(NativeGl.GL_COPY_WRITE_BUFFER, read)
                    val patch = ByteBuffer.allocateDirect(4).put(0).put(1).put(2).put(0).flip().position(1).limit(3)
                    val input = DirectJvmBuffer(patch)
                    upload.write(input, offset = 2L)
                    assertEquals(1, input.position())
                    bytes[2] = 1
                    bytes[3] = 2
                    upload.copyTo(download, BUFFER_SIZE - 2L, sourceOffset = 1L, destinationOffset = 2L)
                    val expected = bytes.copyOfRange(1, bytes.lastIndex)
                    val output = ByteArray(BUFFER_SIZE) { -1 }
                    rejectInvalidReads(download, output)
                    BufferRange(download, 2L, expected.size.toLong()).readInto(output, destinationOffset = 1, bytes = expected.size)
                    assertArrayEquals(ByteArray(BUFFER_SIZE) { -1 }.also { expected.copyInto(it, 1) }, output)
                    assertArrayEquals(expected, download.read(2L, BUFFER_SIZE - 2))
                    assertHost(NativeGl.GL_COPY_READ_BUFFER, write)
                    assertHost(NativeGl.GL_COPY_WRITE_BUFFER, read)
                }
            }
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeContext.releaseDevice()
            NativeGl.glDeleteBuffers(write)
            NativeGl.glDeleteBuffers(read)
        }
    }

    @Test
    fun keepsBorrowedReadMapping() = withPbuffer {
        val target = NativeGl.GL_COPY_READ_BUFFER
        val id = NativeGl.glGenBuffers()
        try {
            bindHost(target, id)
            val host = checkNotNull(NativeGl.glMapBufferRange(target, 0L, 1L, NativeGl.GL_MAP_READ_BIT))
            try {
                val output = byteArrayOf(-1)
                var unmaps = 0
                assertThrows(IllegalStateException::class.java) {
                    copyReadbackAddress(output, 0, 1, { NativeGl.nglMapBufferRange(target, 0L, 1L, NativeGl.GL_MAP_READ_BIT) }) {
                        unmaps++
                        NativeGl.glUnmapBuffer(target)
                    }
                }
                assertEquals(NativeGl.GL_INVALID_OPERATION, NativeGl.glGetError())
                assertEquals(0, unmaps)
                assertEquals(NativeGl.GL_TRUE, NativeGl.glGetBufferParameteri(target, NativeGl.GL_BUFFER_MAPPED))
                assertEquals(id.toByte(), host.get(0))
                assertArrayEquals(byteArrayOf(-1), output)
            } finally {
                assertTrue(NativeGl.glUnmapBuffer(target))
            }
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glDeleteBuffers(id)
        }
    }

    private fun rejectInvalidReads(buffer: GraphicsBuffer, output: ByteArray) {
        val snapshot = output.copyOf()
        assertThrows(IllegalArgumentException::class.java) { buffer.readInto(output, 2L, output.lastIndex, 2) }
        assertThrows(IllegalArgumentException::class.java) { buffer.readInto(output, 0L, 0, 1) } // Uninitialized prefix.
        assertThrows(IllegalArgumentException::class.java) { buffer.readInto(output, Long.MAX_VALUE, 0, 1) }
        assertThrows(IllegalArgumentException::class.java) { BufferRange(buffer, 2L, 1L).readInto(output, bytes = 2) }
        buffer.readInto(output, sourceOffset = buffer.size, destinationOffset = output.size, bytes = 0)
        assertArrayEquals(snapshot, output)
    }

    private fun sendUploads(buffer: GraphicsBuffer, bytes: ByteArray) {
        val data = DirectJvmBuffer(ByteBuffer.allocateDirect(bytes.size).put(bytes).flip())
        repeat(UPLOAD_COUNT) { buffer.write(data) }
    }

    private fun bindHost(target: Int, id: Int) {
        NativeGl.glBindBuffer(target, id)
        NativeGl.glBufferData(target, ByteBuffer.allocateDirect(1).put(id.toByte()).flip(), NativeGl.GL_STREAM_DRAW)
    }

    private fun assertHost(target: Int, id: Int) {
        assertEquals(id, NativeGl.glGetInteger(target))
        val data = checkNotNull(NativeGl.glMapBufferRange(target, 0L, 1L, NativeGl.GL_MAP_READ_BIT))
        try {
            assertEquals(id.toByte(), data.get(0))
        } finally {
            assertTrue(NativeGl.glUnmapBuffer(target))
        }
    }

    private companion object {

        const val UPLOAD_COUNT = 4096
        const val BUFFER_SIZE = 8
    }
}
