package arc.vk.shader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@Suppress("MagicNumber") // Slice sizes exercise exact alignment boundaries and the ends of pages.
class UniformPagesTest {

    private class Page(val capacity: Int) {

        var released = false
        val flushes = mutableListOf<Int>()

        fun flush(bytes: Int) {
            check(!released && bytes in 1..capacity)
            flushes.add(bytes)
        }

        fun release() {
            check(!released)
            released = true
        }
    }

    private fun pages(size: Int = 16, alignment: Long = 8) = UniformPages(size, alignment, ::Page, Page::flush, Page::release)

    @Test
    fun alignsStartsButFlushesOnlyThroughTheLastWrittenByte() {
        pages().use { pages ->
            pages.flush()
            assertEquals(0, pages.reserve(3))
            val first = pages.current
            assertEquals(8, pages.reserve(2))
            assertEquals(0, pages.reserve(17))
            val large = pages.current
            assertEquals(listOf(10), first.flushes)
            pages.flush()
            assertEquals(listOf(17), large.flushes)
        }
    }

    @Test
    fun reusedPagesMustFitTheNewFramesAllocationOrder() {
        pages().use { pages ->
            pages.reserve(16)
            val first = pages.current
            pages.reserve(1)
            val second = pages.current
            pages.reset()

            assertEquals(0, pages.reserve(16))
            assertSame(first, pages.current)
            assertEquals(0, pages.reserve(19))
            assertNotSame(second, pages.current)
            assertTrue(second.released)
            assertFalse(first.released)
            pages.flush()
            assertEquals(listOf(19), pages.current.flushes)
        }
    }

    @Test
    fun overflowAtTheEndOfAnIntSizedPageMovesToTheNextPage() {
        pages(Int.MAX_VALUE, 256).use { pages ->
            assertEquals(0, pages.reserve(Int.MAX_VALUE - 8))
            val first = pages.current
            assertEquals(0, pages.reserve(16))
            assertNotSame(first, pages.current)
            assertEquals(listOf(Int.MAX_VALUE - 8), first.flushes)
        }
    }

    @Test
    fun failedGrowthKeepsTheUnusedCachedPageAvailable() {
        val pages = UniformPages(16, 8L, {
            check(it <= 16) { "Synthetic allocation limit" }
            Page(it)
        }, Page::flush, Page::release)
        pages.use {
            pages.reserve(16)
            val original = pages.current
            pages.reset()
            assertThrows(IllegalStateException::class.java) { pages.reserve(17) }
            assertFalse(original.released)
            assertEquals(0, pages.reserve(8))
            assertSame(original, pages.current)
        }
    }

    @Test
    fun rejectsInvalidAllocationSizesAndAlignment() {
        assertThrows(IllegalArgumentException::class.java) { pages(0) }
        assertThrows(IllegalArgumentException::class.java) { pages(alignment = 0) }
        assertThrows(IllegalArgumentException::class.java) { pages(alignment = 3) }
        pages().use { pages ->
            assertThrows(IllegalArgumentException::class.java) { pages.reserve(0) }
            assertThrows(IllegalArgumentException::class.java) { pages.reserve(-1) }
        }
    }
}
