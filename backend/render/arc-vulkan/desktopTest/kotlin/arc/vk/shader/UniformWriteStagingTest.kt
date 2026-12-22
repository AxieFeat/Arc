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
    private val staging = UniformWriteStaging()

    @Test
    fun failedWritesKeepPublishedBytes() {
        assertThrows(IllegalStateException::class.java) {
            staging.write(target, 1, 2) {
                writeByte(0)
                error("Cancel update")
            }
        }
        assertFalse(staging.writing)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), values)
        assertEquals(1, staging.write(target, 2, 2) { writeByte(0) })
        assertArrayEquals(byteArrayOf(1, 2, 0, 4), values)
    }

    @Test
    fun onlyCommitsTheAdvancedPrefix() {
        val count = staging.write(target, 1, 3) {
            assertEquals(2.toByte(), readByte())
            writeByte(1)
            this[2] = 0.toByte()
        }
        assertEquals(2, count)
        assertArrayEquals(byteArrayOf(1, 2, 1, 4), values)
    }

    @Test
    fun rejectsNestedUpdates() {
        val count = staging.write(target, 1, 2) {
            assertThrows(IllegalStateException::class.java) { staging.write(target, 0, 4) { writeInt(0) } }
            writeByte(0)
        }
        assertEquals(1, count)
        assertArrayEquals(byteArrayOf(1, 0, 3, 4), values)
    }

    @Test
    fun rejectsInvalidSlices() {
        assertEquals(0, staging.write(target, 4, 0) {})
        assertThrows(IllegalArgumentException::class.java) { staging.write(target, -1, 1) {} }
        assertThrows(IllegalArgumentException::class.java) { staging.write(target, 3, 2) {} }
        assertThrows(IllegalArgumentException::class.java) { staging.write(target, 1, Int.MAX_VALUE) {} }
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), values)
    }
}
