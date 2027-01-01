package arc.samples

import arc.ArcSession
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class ArcSessionTest : ArcSessionFixture() {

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
    fun suppressesPresentationFailure() = runTest {
        val draw = IllegalStateException("Drawing failed")
        val present = IllegalStateException("Presentation failed")
        val host = Host().apply { onEnd = { throw present } }
        val scheduler = Scheduler()
        val session = ArcSession.create(host, scheduler)
        session.onFrame { throw draw }
        session.start()

        val failure = assertFailsWith<IllegalStateException> { scheduler.callback.onFrame(0) }
        assertSame(draw, failure)
        assertSame(present, failure.suppressedExceptions.single())
        assertEquals(1, host.ends)
        assertEquals(0L, session.completedFrames)
        assertEquals(1, scheduler.cancellations)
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
}
