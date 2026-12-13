package arc.samples

import arc.ArcSession
import arc.FrameScheduler
import arc.window.SurfaceHost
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

@Suppress("MagicNumber")
class ArcSessionTest {

    @Test
    fun presentsOncePerCallback() = runTest {
        val host = Host()
        val scheduler = Scheduler()
        val session = ArcSession.create(host, scheduler)
        assertTrue(host.ready)

        var draws = 0
        session.onFrame {
            assertEquals(host.ends + 1, host.begins)
            draws++
        }

        session.start()
        session.start()
        assertEquals(1, scheduler.subscriptions)
        assertFailsWith<IllegalStateException> { session.frame(0) }

        repeat(30) { scheduler.callback.onFrame(it * 16_000_000L) }
        assertEquals(30L, session.completedFrames)
        assertEquals(30, draws)
        assertEquals(30, host.begins)
        assertEquals(30, host.ends)

        session.close()
        session.close()
        scheduler.callback.onFrame(1_000_000_000L)
        assertEquals(1, scheduler.cancellations)
        assertEquals(30, host.ends)
        assertFailsWith<IllegalStateException> { session.start() }
    }

    @Test
    fun skipsUnavailableSurfaces() = runTest {
        val host = Host()
        val scheduler = Scheduler()
        val deltas = mutableListOf<Double>()

        ArcSession.create(host, scheduler).use { session ->
            session.onFrame {
                assertEquals(host.width, it.width)
                assertEquals(host.height, it.height)
                deltas += it.deltaSeconds
            }
            session.start()

            scheduler.callback.onFrame(0)
            scheduler.callback.onFrame(250_000_000)
            host.isAvailable = false
            scheduler.callback.onFrame(1_000_000_000)
            host.isAvailable = true
            host.width = 0
            scheduler.callback.onFrame(2_000_000_000)
            host.width = 1280
            host.height = 0
            scheduler.callback.onFrame(3_000_000_000)
            assertEquals(2, host.begins)
            assertEquals(2, host.ends)
            assertEquals(3, host.idleTicks)

            host.height = 720
            scheduler.callback.onFrame(4_000_000_000)
            assertEquals(listOf(0.0, 0.25, 0.0), deltas)
            assertEquals(3L, session.completedFrames)
        }
    }

    @Test
    fun rejectsNestedFrames() = runTest {
        val host = Host()
        ArcSession.create(host).use { session ->
            session.onFrame {
                assertFailsWith<IllegalStateException> { session.frame(0) }
            }
            session.start()
            session.frame(0)
            assertEquals(1, host.begins)
            assertEquals(1, host.ends)
        }
    }

    @Test
    fun discardsPausedTime() = runTest {
        val host = Host()
        var cameraX = 0.0
        ArcSession.create(host).use { session ->
            session.onFrame { cameraX += 4.0 * it.deltaSeconds }
            session.start()
            session.frame(0)
            session.frame(250_000_000)
            assertEquals(1.0, cameraX)

            session.pause()
            session.start()
            session.frame(1_000_000_000)
            session.resume()
            session.frame(60_000_000_000)
            assertEquals(1.0, cameraX)

            session.frame(60_250_000_000)
            assertEquals(2.0, cameraX)
            assertEquals(4, host.ends)
        }
    }

    @Test
    fun closesFailedFrameOnce() = runTest {
        val host = Host()
        val scheduler = Scheduler()
        val session = ArcSession.create(host, scheduler)
        session.onFrame { error("Scene failed") }
        session.start()

        assertFailsWith<IllegalStateException> { scheduler.callback.onFrame(0) }
        scheduler.callback.onFrame(1)
        assertEquals(1, host.begins)
        assertEquals(1, host.ends)
        assertEquals(0L, session.completedFrames)
        assertEquals(1, scheduler.cancellations)
    }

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

    private class Host : SurfaceHost {

        override var width = 720
        override var height = 420
        override var isAvailable = true
        override var surfaceGeneration = 1L
        override var deviceGeneration = 1L

        var ready = false
        var idleTicks = 0
        var begins = 0
        var ends = 0
        var onBegin: (() -> Unit)? = null

        override suspend fun prepare() {
            yield()
            ready = true
        }

        override fun onIdle() {
            idleTicks++
        }

        override fun beginFrame() {
            check(ready && begins == ends)
            begins++
            onBegin?.invoke()
        }

        override fun endFrame() {
            check(begins == ends + 1)
            ends++
        }
    }

    private class Scheduler : FrameScheduler {

        lateinit var callback: FrameScheduler.Callback
        var subscriptions = 0
        var cancellations = 0

        override fun schedule(callback: FrameScheduler.Callback): AutoCloseable {
            this.callback = callback
            subscriptions++
            return AutoCloseable { cancellations++ }
        }
    }
}
