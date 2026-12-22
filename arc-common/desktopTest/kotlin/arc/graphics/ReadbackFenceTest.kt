package arc.graphics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReadbackFenceTest {

    @Test
    fun retiresOnlySignaledFence() {
        val fence = ReadbackFence()
        val released = mutableListOf<Long>()
        val blocks = mutableListOf<Boolean>()
        val wait: (Long, Boolean) -> Boolean = { handle, block ->
            assertEquals(1L, handle)
            blocks.add(block)
            block
        }
        assertTrue(fence.ready(false, wait, released::add))
        fence.record({ 1L }, released::add)
        assertFalse(fence.ready(false, wait, released::add))
        assertTrue(released.isEmpty())
        assertTrue(fence.ready(true, wait, released::add))
        repeat(4) { assertTrue(fence.ready(false, wait, released::add)) }
        fence.clear(released::add)
        assertEquals(listOf(false, true), blocks)
        assertEquals(listOf(1L), released)
    }

    @Test
    fun replacesAndClosesOnce() {
        val fence = ReadbackFence()
        val released = mutableListOf<Long>()
        fence.record({ 1L }, released::add)
        fence.record({ 2L }, released::add)
        assertEquals(listOf(1L), released)
        fence.clear(released::add)
        fence.clear(released::add)
        assertEquals(listOf(1L, 2L), released)
    }

    @Test
    fun failedWaitRetainsOwnership() {
        val fence = ReadbackFence()
        val released = mutableListOf<Long>()
        fence.record({ 1L }, released::add)
        assertFailsWith<IllegalStateException> {
            fence.ready(false, { _, _ -> error("Wait failed") }, released::add)
        }
        assertTrue(released.isEmpty())
        assertTrue(fence.ready(false, { _, _ -> true }, released::add))
        assertEquals(listOf(1L), released)
    }

    @Test
    fun failedFenceCannotSignalCopy() {
        val fence = ReadbackFence()
        val released = mutableListOf<Long>()
        fence.record({ 1L }, released::add)
        assertFailsWith<IllegalStateException> { fence.record({ 0L }, released::add) }
        assertFailsWith<IllegalStateException> {
            fence.ready(false, { _, _ -> true }, released::add)
        }
        fence.record({ 2L }, released::add)
        assertTrue(fence.ready(false, { handle, _ -> handle == 2L }, released::add))
        assertEquals(listOf(1L, 2L), released)
    }

    @Test
    fun failingReleaseIsNotRetried() {
        val fence = ReadbackFence()
        val released = mutableListOf<Long>()
        fence.record({ 1L }, released::add)
        assertFailsWith<IllegalStateException> {
            fence.ready(true, { _, _ -> true }) {
                released.add(it)
                error("Release failed")
            }
        }
        fence.clear(released::add)
        assertEquals(listOf(1L), released)
    }
}
