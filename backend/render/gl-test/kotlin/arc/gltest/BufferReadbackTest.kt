package arc.gltest

import arc.ArcObjectProvider
import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import com.ditchoom.buffer.DirectJvmBuffer
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.nio.ByteBuffer

/** Exercises actual native sync objects and nonzero source and destination offsets. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class BufferReadbackTest {

    @Test
    fun pollsAfterBlockingRead() = withPbuffer {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        val device = NativeContext.device
        val size = 8
        try {
            device.createBuffer(BufferDescription(size.toLong(), setOf(BufferUsage.TRANSFER_SOURCE), MemoryUsage.STREAM)).use { source ->
                device.createBuffer(BufferDescription(size.toLong(), setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK)).use { target ->
                    val bytes = ByteArray(size) { it.toByte() }
                    source.write(DirectJvmBuffer(ByteBuffer.allocateDirect(size).put(bytes).flip()))
                    source.copyTo(target, 4L, sourceOffset = 2L, destinationOffset = 1L)
                    val expected = bytes.copyOfRange(2, size - 2)
                    assertArrayEquals(expected, target.read(1L, 4))
                    repeat(POLL_COUNT) { assertTrue(target.isReady) }
                    assertArrayEquals(expected, target.read(1L, 4))

                    source.copyTo(target, 4L, destinationOffset = 1L)
                    source.copyTo(target, 4L, sourceOffset = 4L, destinationOffset = 1L)
                    assertArrayEquals(bytes.copyOfRange(4, size), target.read(1L, 4))
                    assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
                }
            }
        } finally {
            NativeContext.releaseDevice()
        }
    }

    private companion object {

        const val POLL_COUNT = 4096
    }
}
