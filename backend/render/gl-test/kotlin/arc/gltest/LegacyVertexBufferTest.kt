package arc.gltest

import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import com.ditchoom.buffer.DirectJvmBuffer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import java.nio.ByteBuffer

/** Checks actual driver storage, not just the wrapper's active byte and allocation counts. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class LegacyVertexBufferTest {

    @Test
    fun rewritesOnlyInitializedBytes() = withPassContext {
        val host = NativeGl.glGenBuffers()
        try {
            NativeGl.glBindBuffer(NativeGl.GL_ARRAY_BUFFER, host)
            val layout = VertexFormat.builder().add(VertexFormatElement.COLOR).build()
            val first = source(3, 0)
            LegacyBuffer(DrawerMode.TRIANGLES, layout, DirectJvmBuffer(first), 3).use { buffer ->
                layout.clear()
                assertEquals(STRIDE, buffer.format.nextOffset)
                assertThrows(UnsupportedOperationException::class.java) { buffer.format.clear() }
                checkStorage(buffer, first, 3, 3 * STRIDE, host)
                rewrite(buffer, vertices = 1, capacity = 3 * STRIDE, host = host)
                rewrite(buffer, vertices = 4, capacity = GROWN_VERTICES * STRIDE, host = host)
                rewrite(buffer, vertices = GROWN_VERTICES, capacity = GROWN_VERTICES * STRIDE, host = host)
                rewrite(buffer, vertices = 0, capacity = GROWN_VERTICES * STRIDE, host = host)
                assertThrows(IllegalArgumentException::class.java) { buffer.write(DirectJvmBuffer(first), 4) }
                assertThrows(ArithmeticException::class.java) { buffer.write(DirectJvmBuffer(first), Int.MAX_VALUE) }
                checkStorage(buffer, first, 0, GROWN_VERTICES * STRIDE, host)
            }
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glDeleteBuffers(host)
        }
    }

    @Test
    fun emptyBuffersGrowFromZero() = withPassContext {
        val layout = VertexFormat.builder().add(VertexFormatElement.COLOR).build()
        val host = NativeGl.glGetInteger(NativeGl.GL_ARRAY_BUFFER_BINDING)
        val empty = source(0, 0)
        LegacyBuffer(DrawerMode.TRIANGLES, layout, DirectJvmBuffer(empty), 0).use { buffer ->
            checkStorage(buffer, empty, 0, 0, host)
            rewrite(buffer, vertices = 1, capacity = STRIDE, host = host)
        }
        assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
    }

    @Test
    fun validatesLocationsNotPadding() = withPassContext {
        val maximum = NativeGl.glGetInteger(NativeGl.GL_MAX_VERTEX_ATTRIBS)
        val builder = VertexFormat.builder()
        repeat(maximum) { builder.add(VertexFormatElement.PADDING) }
        val invalid = builder.add(VertexFormatElement.POSITION).build()
        val source = DirectJvmBuffer(ByteBuffer.allocateDirect(invalid.nextOffset))
        assertThrows(IllegalArgumentException::class.java) { LegacyArray(DrawerMode.TRIANGLES, invalid, source, 1).close() }
        assertThrows(IllegalArgumentException::class.java) { LegacyBuffer(DrawerMode.TRIANGLES, invalid, source, 1).close() }

        val valid = VertexFormat.builder().add(VertexFormatElement.POSITION)
        repeat(maximum) { valid.add(VertexFormatElement.PADDING) }
        LegacyArray(DrawerMode.TRIANGLES, valid.build(), source, 1).close()
        assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
    }

    private fun rewrite(buffer: LegacyBuffer, vertices: Int, capacity: Int, host: Int) {
        val input = source(vertices, vertices + 1)
        buffer.write(DirectJvmBuffer(input), vertices)
        checkStorage(buffer, input, vertices, capacity, host)
    }

    private fun checkStorage(buffer: LegacyBuffer, input: ByteBuffer, vertices: Int, capacity: Int, host: Int) {
        assertEquals(host, NativeGl.glGetInteger(NativeGl.GL_ARRAY_BUFFER_BINDING))
        assertEquals(vertices, buffer.vertices)
        val active = STRIDE * vertices
        assertEquals(active, buffer.activeBytes)
        assertEquals(capacity, buffer.size)
        assertEquals(PREFIX_BYTES, input.position())
        assertEquals(input.capacity() - PREFIX_BYTES, input.limit())
        buffer.bind()
        try {
            assertEquals(capacity, NativeGl.glGetBufferParameteri(NativeGl.GL_ARRAY_BUFFER, NativeGl.GL_BUFFER_SIZE))
            if (active == 0) return
            val mapped = checkNotNull(NativeGl.glMapBufferRange(NativeGl.GL_ARRAY_BUFFER, 0, active.toLong(), NativeGl.GL_MAP_READ_BIT))
            try {
                for (offset in 0 until active) {
                    assertEquals(input[PREFIX_BYTES + offset], mapped[offset])
                }
            } finally {
                assertTrue(NativeGl.glUnmapBuffer(NativeGl.GL_ARRAY_BUFFER))
            }
        } finally {
            NativeGl.glBindBuffer(NativeGl.GL_ARRAY_BUFFER, host)
        }
    }

    private fun source(vertices: Int, salt: Int): ByteBuffer {
        val bytes = STRIDE * vertices
        val input = ByteBuffer.allocateDirect(PREFIX_BYTES + bytes + PREFIX_BYTES)
        for (index in 0 until input.capacity()) {
            input.put(index, (index + salt).toByte())
        }
        return input.position(PREFIX_BYTES).limit(PREFIX_BYTES + bytes)
    }

    private companion object {

        const val GROWN_VERTICES = 6
        const val STRIDE = 4
        const val PREFIX_BYTES = 4
    }
}
