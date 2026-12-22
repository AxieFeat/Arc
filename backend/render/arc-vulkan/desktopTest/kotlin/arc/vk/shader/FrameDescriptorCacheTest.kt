package arc.vk.shader

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/** Covers mutable lookups, immutable recorded keys and frame pool resets without a GPU. */
class FrameDescriptorCacheTest {

    /** Changing any field creates a distinct set, even if a mutable lookup object is reused. */
    @Test
    fun snapshotsAllBindingFields() {
        val cache = FrameDescriptorCache()
        val lookup = FrameDescriptorCache.Key(2, 3)
        for (index in lookup.data.indices) {
            lookup.data[index] = index + 1L
        }
        var allocated = 0L
        fun resolve() = cache.getOrCreate(lookup) { ++allocated }
        val first = resolve()
        for (index in lookup.data.indices) {
            val original = lookup.data[index]
            lookup.data[index] = original + 1
            assertEquals(index + 2L, resolve())
            assertEquals(index + 2L, resolve())
            lookup.data[index] = original
            assertEquals(first, resolve())
        }
        val equal = FrameDescriptorCache.Key(2, 3)
        lookup.data.copyInto(equal.data)
        assertEquals(first, cache.getOrCreate(equal) { error("Equal signature was not found") })
        cache.clear()
        assertEquals(lookup.data.size + 2L, resolve())
    }

    /** Failed native descriptor initialization cannot publish a partially written set. */
    @Test
    fun retriesFailedSetCreation() {
        val cache = FrameDescriptorCache()
        val lookup = FrameDescriptorCache.Key(1, 3)
        assertThrows(IllegalStateException::class.java) {
            cache.getOrCreate(lookup) { error("Descriptor write failed") }
        }
        assertEquals(1L, cache.getOrCreate(lookup) { 1L })
    }
}
