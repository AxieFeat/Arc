package arc.graphics

import com.ditchoom.buffer.PlatformBuffer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class BufferReadIntoTest {

    @Test
    fun supportsExistingReadDrivers() {
        val source = LegacyReadback(Long.MAX_VALUE)
        val output = byteArrayOf(-1, -1, -1, -1)
        val view = BufferRange(source).slice(Long.MAX_VALUE - 4, 4)
        view.readInto(output, sourceOffset = 1L, destinationOffset = 1)
        assertEquals(Long.MAX_VALUE - 3L, source.lastOffset)
        assertEquals(1, source.reads)
        assertContentEquals(byteArrayOf(-1, 0, 1, 2), output)
        view.readInto(output, sourceOffset = 4L, destinationOffset = output.size)
        assertEquals(1, source.reads)
        assertContentEquals(byteArrayOf(-1, 0, 1, 2), output)
    }

    @Test
    fun validatesBeforeReading() {
        val source = LegacyReadback(8L)
        val output = byteArrayOf(1, 2, 3, 4)
        val snapshot = output.copyOf()
        assertFailsWith<IllegalArgumentException> { source.readInto(output, sourceOffset = Long.MIN_VALUE) }
        assertFailsWith<IllegalArgumentException> { source.readInto(output, sourceOffset = Long.MAX_VALUE) }
        assertFailsWith<IllegalArgumentException> { source.readInto(output, destinationOffset = Int.MIN_VALUE) }
        assertFailsWith<IllegalArgumentException> { source.readInto(output, destinationOffset = Int.MAX_VALUE, bytes = 0) }
        assertFailsWith<IllegalArgumentException> { source.readInto(output, destinationOffset = 2, bytes = 3) }
        assertFailsWith<IllegalArgumentException> { source.readInto(output, bytes = -1) }
        assertFailsWith<IllegalArgumentException> { BufferRange(source, 1, 2).readInto(output) }
        source.initialized = false
        assertFailsWith<IllegalArgumentException> { source.readInto(output) }
        source.readInto(output, sourceOffset = source.size, bytes = 0)
        source.memoryUsage = MemoryUsage.STREAM
        assertFailsWith<IllegalArgumentException> { source.readInto(output, bytes = 0) }
        source.memoryUsage = MemoryUsage.READBACK
        source.cleanup()
        assertFailsWith<IllegalStateException> { source.readInto(output, bytes = 0) }
        assertEquals(0, source.reads)
        assertContentEquals(snapshot, output)
    }

    private class LegacyReadback(override val size: Long) : GraphicsBuffer {

        override val device get() = error("No actual device is used")
        override val usage = setOf(BufferUsage.TRANSFER_DESTINATION)
        override var memoryUsage = MemoryUsage.READBACK
        override val isReady get() = error("Validation must not poll")
        var lastOffset = -1L
        var reads = 0
        var initialized = true
        private var closed = false

        override fun read(offset: Long, bytes: Int): ByteArray {
            reads++
            lastOffset = offset
            return ByteArray(bytes) { it.toByte() }
        }

        override fun requireInitialized(offset: Long, bytes: Long) {
            check(!closed)
            require(initialized || bytes == 0L)
        }

        override fun write(data: PlatformBuffer, offset: Long, bytes: Int) = error("Unexpected upload")
        override fun copyTo(destination: GraphicsBuffer, bytes: Long, sourceOffset: Long, destinationOffset: Long) = error("Unexpected copy")

        override fun cleanup() {
            closed = true
        }
    }
}
