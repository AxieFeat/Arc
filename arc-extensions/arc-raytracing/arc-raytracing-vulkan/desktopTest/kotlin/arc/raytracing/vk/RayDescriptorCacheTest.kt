package arc.raytracing.vk

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@Suppress("MagicNumber") // Explicit descriptor handles and submission serials.
class RayDescriptorCacheTest {

    @Test
    fun validatesEveryNativeBinding() {
        val cache = RayDescriptorCache()
        cache.prepare(1, 2, 3, 4, 16)
        assertEquals(0L, cache.find(1, 2, 3, 4, 16))
        cache.publish(5)
        assertEquals(5L, cache.find(1, 2, 3, 4, 16))
        assertEquals(0L, cache.find(2, 2, 3, 4, 16))
        assertEquals(0L, cache.find(1, 3, 3, 4, 16))
        assertEquals(0L, cache.find(1, 2, 4, 4, 16))
        assertEquals(0L, cache.find(1, 2, 3, 5, 16))
        assertEquals(0L, cache.find(1, 2, 3, 4, 32))
        cache.prepare(2, 2, 3, 4, 16)
        assertEquals(0L, cache.find(2, 2, 3, 4, 16))
        cache.publish(6)
        assertEquals(6L, cache.find(2, 2, 3, 4, 16))
    }
}
