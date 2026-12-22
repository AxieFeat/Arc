package arc.samples

import arc.ArcSession
import arc.FrameScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class SessionRecoveryTest : ArcSessionFixture() {

    @Test
    fun closesSynchronousSubscription() = runTest {
        val host = Host()
        var cancelled = false
        val scheduler = FrameScheduler { callback ->
            callback.onFrame(0)
            AutoCloseable { cancelled = true }
        }

        val session = ArcSession.create(host, scheduler)
        session.onFrame { session.close() }
        session.start()
        assertTrue(cancelled)
        assertEquals(1, host.ends)
    }

    @Test
    fun separatesSurfaceAndDevice() = runTest {
        val host = Host()
        val frames = mutableListOf<Pair<Long, Long>>()
        val changes = mutableListOf<Pair<Long, Long>>()

        ArcSession.create(host).use { session ->
            session.onDeviceChanged { previous, current -> changes += previous to current }
            session.onFrame {
                frames += it.surfaceGeneration to it.deviceGeneration
                if (it.deviceGeneration == 2L) assertEquals(0.0, it.deltaSeconds)
            }
            session.start()
            session.frame(0)
            host.isAvailable = false
            session.frame(1)
            host.surfaceGeneration++
            host.isAvailable = true
            session.frame(2)
            assertTrue(changes.isEmpty())

            host.deviceGeneration++
            host.surfaceGeneration++
            session.frame(3)
            assertEquals(listOf(1L to 1L, 2L to 1L, 3L to 2L), frames)
            assertEquals(listOf(1L to 2L), changes)
        }
    }

    @Test
    fun detectsSwapDuringAcquire() = runTest {
        val host = Host()
        val changes = mutableListOf<Long>()
        ArcSession.create(host).use { session ->
            session.onDeviceChanged { _, current -> changes += current }
            session.onFrame {
                assertEquals(host.deviceGeneration, it.deviceGeneration)
                assertEquals(0.0, it.deltaSeconds)
                if (host.begins == 2) assertEquals(listOf(2L), changes)
            }
            session.start()
            session.frame(0)
            host.onBegin = { host.deviceGeneration++ }
            session.frame(1)
            assertEquals(2, host.ends)
        }
    }

    @Test
    fun ignoresStaleDeviceLoads() = runTest {
        val host = Host()
        var uploads = 0
        ArcSession.create(host).use { session ->
            session.loadResource({
                yield()
                host.surfaceGeneration++
            }) { uploads++ }
            assertFailsWith<CancellationException> {
                session.loadResource({
                    yield()
                    host.deviceGeneration++
                }) { uploads++ }
            }
            assertEquals(1, uploads)
        }
    }

    @Test
    fun ignoresLateCompletion() = runTest {
        val session = ArcSession.create(Host())
        val pending = CompletableDeferred<Unit>()
        var uploads = 0
        val request = launch(start = CoroutineStart.UNDISPATCHED) {
            session.loadResource({
                // Simulate a platform callback that cannot be interrupted after dispatch.
                withContext(NonCancellable) { pending.await() }
            }) { uploads++ }
        }

        session.close()
        pending.complete(Unit)
        request.join()
        assertTrue(request.isCancelled)
        assertEquals(0, uploads)
        assertFailsWith<IllegalStateException> { session.loadResource({ Unit }) { uploads++ } }
    }
}
