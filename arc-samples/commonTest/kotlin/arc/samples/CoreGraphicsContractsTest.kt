package arc.samples

import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GraphicsBuffer
import arc.graphics.MemoryUsage
import com.ditchoom.buffer.PlatformBuffer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

@Suppress("MagicNumber") // Byte offsets in these test vectors are intentionally explicit.
internal class CoreGraphicsContractsTest {

    @Test
    fun addressesNestedBufferRanges() {
        val source = RecordingBuffer(32)
        val destination = RecordingBuffer(64)
        val range = BufferRange(source, 8, 16).slice(3, 5)
        val other = BufferRange(destination, 24, 6)
        assertEquals(11, range.offset)
        assertEquals(0, range.slice(5).size)

        packed(8) { data ->
            data.position(4)
            range.write(data, 1)
            assertEquals(12L to 4, source.writeAt)
            assertEquals(4, data.position())
            assertFailsWith<IllegalArgumentException> { range.write(data, 2) }
        }
        range.copyTo(other, 3, 2, 1)
        assertEquals(Triple(13L, 25L, 3L), source.copyAt)
        assertFailsWith<IllegalArgumentException> { range.copyTo(other, 3, 3, 0) }
        assertFailsWith<IllegalArgumentException> { range.copyTo(other, 3, 0, 4) }
        assertEquals(1, source.copies)
        range.read(offset = 2)
        assertEquals(13L to 3, source.readAt)
        assertFailsWith<IllegalArgumentException> { range.read(3, 3) }
    }

    @Test
    fun checksLongBoundariesBeforeNarrowing() {
        // A virtual allocation exercises address arithmetic without allocating gigabytes.
        val source = RecordingBuffer(Long.MAX_VALUE)
        val range = BufferRange(source)
        assertFailsWith<IllegalArgumentException> { source.read() }
        assertFailsWith<IllegalArgumentException> { range.read() }
        assertFailsWith<IllegalArgumentException> { range.slice(Long.MIN_VALUE) }
        assertFailsWith<IllegalArgumentException> { range.slice(Long.MAX_VALUE, 1) }

        val tail = range.slice(Long.MAX_VALUE - 4)
        assertFailsWith<IllegalArgumentException> { tail.slice(1, Long.MAX_VALUE) }
        tail.read(1)
        assertEquals(Long.MAX_VALUE - 3 to 3, source.readAt)
        tail.read(4)
        assertEquals(Long.MAX_VALUE to 0, source.readAt)
    }

    private class RecordingBuffer(override val size: Long) : GraphicsBuffer {

        override val device get() = error("No actual device is used")
        override val usage = setOf(BufferUsage.TRANSFER_SOURCE, BufferUsage.TRANSFER_DESTINATION)
        override val memoryUsage = MemoryUsage.STATIC
        override val isReady = true
        var writeAt: Pair<Long, Int>? = null
        var readAt: Pair<Long, Int>? = null
        var copyAt: Triple<Long, Long, Long>? = null
        var copies = 0

        override fun write(data: PlatformBuffer, offset: Long, bytes: Int) {
            writeAt = offset to bytes
        }

        override fun copyTo(destination: GraphicsBuffer, bytes: Long, sourceOffset: Long, destinationOffset: Long) {
            copyAt = Triple(sourceOffset, destinationOffset, bytes)
            copies++
        }

        override fun read(offset: Long, bytes: Int): ByteArray {
            readAt = offset to bytes
            return byteArrayOf()
        }

        override fun requireInitialized(offset: Long, bytes: Long) = Unit
        override fun cleanup() = Unit
    }
}
