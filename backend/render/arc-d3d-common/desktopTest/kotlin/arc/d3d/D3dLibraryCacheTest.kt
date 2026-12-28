package arc.d3d

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class D3dLibraryCacheTest {

    @Test
    fun oneSuccessfulLoadPerBackend() {
        val attempts = mutableListOf<String>()
        val cache = D3dLibraryCache { id -> attempts.add(id) }
        repeat(3) { cache.load(D3D11) }
        repeat(2) { cache.load(D3D12) }
        assertEquals(listOf(D3D11, D3D12), attempts)
    }

    @Test
    fun retriesFailedLoad() {
        var attempts = 0
        val cache = D3dLibraryCache { if (++attempts == 1) error("Load failed") }
        assertEquals("Load failed", assertFailsWith<IllegalStateException> { cache.load(D3D11) }.message)
        cache.load(D3D11)
        cache.load(D3D11)
        assertEquals(2, attempts)
    }

    @Test
    fun concurrentLoadIsDeduplicated() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val attempts = AtomicInteger()
        val cache = D3dLibraryCache {
            attempts.incrementAndGet()
            entered.countDown()
            check(release.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        }
        Executors.newFixedThreadPool(2).use { workers ->
            val first = workers.submit { cache.load(D3D11) }
            try {
                assertTrue(entered.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                val second = workers.submit { cache.load(D3D11) }
                release.countDown()
                first.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                assertEquals(1, attempts.get())
            } finally {
                release.countDown()
            }
        }
    }

    @Test
    fun retriesAfterRecursiveLoad() {
        val reference = AtomicReference<D3dLibraryCache>()
        var recurse = true
        val cache = D3dLibraryCache { id -> if (recurse) reference.get().load(id) }
        reference.set(cache)
        val failure = assertFailsWith<IllegalStateException> { cache.load(D3D11) }
        assertTrue(failure.message.orEmpty().contains("Recursive"))
        recurse = false
        cache.load(D3D11)
        cache.load(D3D11)
    }

    private companion object {

        const val D3D11 = "d3d11"
        const val D3D12 = "d3d12"
        const val TIMEOUT_SECONDS = 5L
    }
}
