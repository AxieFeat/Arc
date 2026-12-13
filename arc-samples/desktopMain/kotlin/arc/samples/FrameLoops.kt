package arc.samples

import arc.Application
import arc.ArcSession
import arc.FrameScheduler
import arc.window.ApplicationSurfaceHost
import java.util.Properties
import kotlin.time.TimeSource

private const val FRAME_COUNT = 30

internal suspend fun Application.runFrameLoops(draw: () -> Unit, report: Properties, captureManual: () -> Unit) {
    val host = ApplicationSurfaceHost(this)
    val clock = TimeSource.Monotonic.markNow()

    ArcSession.create(host).use { session ->
        session.onFrame { draw() }
        session.start()

        repeat(FRAME_COUNT) {
            session.frame(clock.elapsedNow().inWholeNanoseconds)
        }

        report["manualFrames"] = session.completedFrames.toString()
        check(session.completedFrames == FRAME_COUNT.toLong())
        captureManual()
    }

    val scheduler = DesktopScheduler()
    ArcSession.create(host, scheduler).use { session ->
        session.onFrame { frame ->
            if (session.completedFrames == FRAME_COUNT / 2L) {
                check(frame.deltaSeconds == 0.0) { "Pause time leaked into the next frame" }
                report["resumeDeltaSeconds"] = frame.deltaSeconds.toString()
            }
            draw()
        }

        session.start()
        session.start()

        repeat(FRAME_COUNT) { index ->
            if (index == FRAME_COUNT / 2) {
                session.pause()
                session.resume()
            }
            scheduler.dispatch(clock.elapsedNow().inWholeNanoseconds)
        }

        report["callbacks"] = scheduler.callbacks.toString()
        report["callbackFrames"] = session.completedFrames.toString()
        check(session.completedFrames == FRAME_COUNT.toLong() && scheduler.callbacks == FRAME_COUNT)
    }

    check(scheduler.callback == null) { "The session left a frame callback registered" }
}

/**
 * The desktop host dispatches ticks on the same thread that owns the graphics context.
 */
private class DesktopScheduler : FrameScheduler {

    var callback: FrameScheduler.Callback? = null
        private set

    var callbacks = 0
        private set

    override fun schedule(callback: FrameScheduler.Callback): AutoCloseable {
        check(this.callback == null) { "A frame loop is already running" }
        this.callback = callback

        return AutoCloseable { this.callback = null }
    }

    fun dispatch(timeNanos: Long) {
        callbacks++
        checkNotNull(callback).onFrame(timeNanos)
    }
}
