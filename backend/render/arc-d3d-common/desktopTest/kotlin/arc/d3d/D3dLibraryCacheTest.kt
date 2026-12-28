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
        repeat(3) { cache.load("d3d11") }
        repeat(2) { cache.load("d3d12") }
        assertEquals(listOf("d3d11", "d3d12"), attempts)
    }

    @Test
    fun failureCanBeRetriedWithoutCachingPartialLoad() {
        var attempts = 0
        val cache = D3dLibraryCache { if (++attempts == 1) error("Load failed") }
        assertEquals("Load failed", assertFailsWith<IllegalStateException> { cache.load("d3d11") }.message)
        cache.load("d3d11")
        cache.load("d3d11")
        assertEquals(2, attempts)
    }

    @Test
    fun concurrentCallersWaitForOneSuccessfulLoad() {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val attempts = AtomicInteger()
        val cache = D3dLibraryCache {
            attempts.incrementAndGet()
            entered.countDown()
            check(release.await(5, TimeUnit.SECONDS))
        }
        Executors.newFixedThreadPool(2).use { workers ->
            val first = workers.submit { cache.load("d3d11") }
            try {
                assertTrue(entered.await(5, TimeUnit.SECONDS))
                val second = workers.submit { cache.load("d3d11") }
                release.countDown()
                first.get(5, TimeUnit.SECONDS)
                second.get(5, TimeUnit.SECONDS)
                assertEquals(1, attempts.get())
            } finally {
                release.countDown()
            }
        }
    }

    @Test
    fun recursiveLoadFailsAndRemainingAttemptCanRetry() {
        val reference = AtomicReference<D3dLibraryCache>()
        var recurse = true
        val cache = D3dLibraryCache { id -> if (recurse) reference.get().load(id) }
        reference.set(cache)
        val failure = assertFailsWith<IllegalStateException> { cache.load("d3d11") }
        assertTrue(failure.message.orEmpty().contains("Recursive"))
        recurse = false
        cache.load("d3d11")
        cache.load("d3d11")
    }
}
