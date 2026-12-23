package arc.graphics

import kotlin.test.Test
import kotlin.test.assertEquals

class IndexedBufferBindingsTest {

    @Test
    fun onlyCapturesBoundRanges() {
        val names = intArrayOf(0, -1, 0, 3)
        val offsetsRead = mutableListOf<Int>()
        val sizesRead = mutableListOf<Int>()
        val wideOffset = Int.MAX_VALUE.toLong() + 1
        val wideSize = wideOffset + 8
        val state = IndexedBufferBindings.capture(
            names.size, names::get,
            start = { slot ->
                offsetsRead.add(slot)
                if (slot == 1) wideOffset else 0
            },
            size = { slot ->
                sizesRead.add(slot)
                if (slot == 1) wideSize else 0
            },
        )
        names.fill(0)
        val restored = mutableListOf<List<Long>>()
        state.restore(
            bindBase = { slot, buffer -> restored.add(listOf(slot.toLong(), buffer.toLong())) },
            bindRange = { slot, buffer, start, size -> restored.add(listOf(slot.toLong(), buffer.toLong(), start, size)) },
        )
        assertEquals(listOf(1, 3), offsetsRead)
        assertEquals(listOf(1, 3), sizesRead)
        assertEquals(listOf(listOf(0L, 0), listOf(1L, -1, wideOffset, wideSize), listOf(2L, 0), listOf(3L, 3)), restored)
    }

    @Test
    fun emptySlotsAreStillRestored() {
        val slots = mutableListOf<Int>()
        val state = IndexedBufferBindings.capture(4, name = { 0 }, start = { error("Unbound offset") }, size = { error("Unbound size") })
        state.restore(
            bindBase = { slot, buffer ->
                assertEquals(0, buffer)
                slots.add(slot)
            },
            bindRange = { _, _, _, _ -> error("Unbound range") },
        )
        assertEquals(listOf(0, 1, 2, 3), slots)
    }
}
