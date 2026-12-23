package arc.gl.graphics

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TimestampSlotsTest {

    @Test
    fun pollsOnlyAvailablePairs() {
        val slots = TimestampSlots(2, 8)
        val issued = mutableListOf<Int>()
        val reads = mutableListOf<Int>()
        val probes = mutableListOf<Int>()
        val values = longArrayOf(254, 1, 1, 3)
        val read: (Int) -> Long = {
            reads.add(it)
            values[it]
        }
        assertNull(slots.poll({ true }, read))
        repeat(2) {
            assertTrue(slots.begin(issued::add))
            slots.end(issued::add)
        }
        assertFalse(slots.begin(issued::add))
        assertEquals(listOf(0, 1, 2, 3), issued)
        var ready = false
        val available: (Int) -> Boolean = { index ->
            probes.add(index)
            ready
        }
        assertNull(slots.poll(available, read))
        assertTrue(reads.isEmpty())
        ready = true
        assertEquals(3L, slots.poll(available, read))
        assertEquals(2L, slots.poll(available, read))
        assertEquals(listOf(1, 1, 3), probes)
        assertEquals(listOf(1, 0, 3, 2), reads)
        assertTrue(slots.begin(issued::add))
        assertEquals(0, issued.last())
    }

    @Test
    fun guardsRecordingAndCapacity() {
        assertThrows(IllegalArgumentException::class.java) { TimestampSlots(0, 64) }
        assertThrows(IllegalArgumentException::class.java) { TimestampSlots(Int.MAX_VALUE, 64) }
        assertThrows(IllegalArgumentException::class.java) { TimestampSlots(1, 0) }
        val slots = TimestampSlots(1, 64)
        assertThrows(IllegalStateException::class.java) { slots.end {} }
        assertTrue(slots.begin {})
        assertThrows(IllegalStateException::class.java) { slots.begin {} }
        slots.end {}
        assertFalse(slots.begin {})
        assertEquals(Long.MAX_VALUE, slots.poll({ true }) { if (it == 0) 0L else -1L })
    }

    @Test
    fun failureKeepsSlotRecoverable() {
        val slots = TimestampSlots(1, 64)
        assertThrows(IllegalStateException::class.java) { slots.begin { error("Stamp failed") } }
        assertTrue(slots.begin {})
        assertThrows(IllegalStateException::class.java) { slots.end { error("Stamp failed") } }
        slots.end {}
        assertThrows(IllegalStateException::class.java) { slots.poll({ true }) { error("Read failed") } }
        assertEquals(1L, slots.poll({ true }) { it.toLong() })
    }
}
