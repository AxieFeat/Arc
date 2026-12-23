package arc.vk.shader

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class UniformWriteStagingTest {

    private val values = byteArrayOf(1, 2, 3, 4)
    private val target = ByteBuffer.wrap(values).order(ByteOrder.nativeOrder())
    private val staging = UniformWriteStaging(target)

    @Test
    fun failedWritesKeepPublishedBytes() {
        assertThrows(IllegalStateException::class.java) {
            staging.write(1, 2) {
                writeByte(0)
                error("Cancel update")
            }
        }
        assertFalse(staging.writing)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), values)
        assertEquals(1, staging.write(2, 2) { writeByte(0) })
        assertArrayEquals(byteArrayOf(1, 2, 0, 4), values)
    }

    @Test
    fun onlyCommitsTheAdvancedPrefix() {
        val count = staging.write(1, 3) {
            assertEquals(2.toByte(), readByte())
            writeByte(1)
            this[2] = 0.toByte()
        }
        assertEquals(2, count)
        assertArrayEquals(byteArrayOf(1, 2, 1, 4), values)
    }

    @Test
    fun rejectsNestedUpdates() {
        val count = staging.write(1, 2) {
            assertThrows(IllegalStateException::class.java) { staging.write(0, 4) { writeInt(0) } }
            writeByte(0)
        }
        assertEquals(1, count)
        assertArrayEquals(byteArrayOf(1, 0, 3, 4), values)
    }

    @Test
    fun ignoresUnchangedWriterBytes() {
        assertEquals(0, staging.write(1, 2) {
            readByte()
            writeByte(3)
        })
        assertEquals(0, staging.write(0, 4) { this[3] = 0.toByte() })
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), values)
        assertEquals(2, staging.write(2, 2) {
            readByte()
            writeByte(0)
        })
        assertArrayEquals(byteArrayOf(1, 2, 3, 0), values)
    }

    @Test
    fun comparesBorrowedRawRanges() {
        val source = ByteBuffer.allocateDirect(8).order(ByteOrder.BIG_ENDIAN)
        val start = 2
        val end = start + values.size
        source.put(start, values).position(start).limit(end)
        assertEquals(0, staging.copy(source))
        source.put(end - 1, 0)
        assertEquals(4, staging.copy(source))
        assertEquals(values.lastIndex, staging.first)
        assertEquals(values.size, staging.end)
        staging.markPublished()
        assertEquals(0, staging.copy(source))
        assertFalse(staging.dirty)
        assertEquals(start, source.position())
        assertEquals(end, source.limit())
        assertArrayEquals(byteArrayOf(1, 2, 3, 0), values)
        source.clear()
        assertThrows(IllegalArgumentException::class.java) { staging.copy(source) }
        assertArrayEquals(byteArrayOf(1, 2, 3, 0), values)
    }

    @Test
    fun rejectsInvalidSlices() {
        assertEquals(0, staging.write(4, 0) {})
        assertThrows(IllegalArgumentException::class.java) { staging.write(-1, 1) {} }
        assertThrows(IllegalArgumentException::class.java) { staging.write(3, 2) {} }
        assertThrows(IllegalArgumentException::class.java) { staging.write(1, Int.MAX_VALUE) {} }
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), values)
    }
}
