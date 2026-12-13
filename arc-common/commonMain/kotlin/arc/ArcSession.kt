package arc

import arc.graphics.RenderFrame
import arc.window.SurfaceHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job

/**
 * Runs one scene on the surface owner's thread. A session owns its subscription, while the
 * application owns the host, scene and graphics resources. All calls must be serialized.
 */
class ArcSession private constructor(
    private val host: SurfaceHost,
    private val scheduler: FrameScheduler?
) : AutoCloseable {

    private enum class State { NEW, RUNNING, PAUSED, CLOSED }

    private class Frame : RenderFrame {
        override var timeNanos = 0L
        override var deltaSeconds = 0.0
        override var width = 0
        override var height = 0
        override var surfaceGeneration = 0L
        override var deviceGeneration = 0L
    }

    private val frame = Frame()
    private var state = State.NEW
    private var subscription: AutoCloseable? = null
    private var render: ((RenderFrame) -> Unit)? = null
    private var deviceChanged: ((Long, Long) -> Unit)? = null
    private var deviceGeneration = host.deviceGeneration
    private val loads = mutableSetOf<Job>()
    private var drawing = false
    private var hasPreviousFrame = false

    private val drawable: Boolean
        get() = state == State.RUNNING && host.isAvailable && host.width > 0 && host.height > 0

    /**
     * Number of successful frames, excluding paused ticks and missing surfaces.
     */
    var completedFrames = 0L
        private set

    /**
     * Sets the drawing callback before [start]. The session opens and closes each frame.
     */
    fun onFrame(callback: (RenderFrame) -> Unit) {
        check(state == State.NEW) { "Set the frame callback before starting the session" }
        render = callback
    }

    /**
     * Requests a reload of owner-managed resources before drawing on a replacement device.
     * The callback receives the previous and current device generations.
     */
    fun onDeviceChanged(callback: (previous: Long, current: Long) -> Unit) {
        check(state == State.NEW) { "Set a device callback before starting the session" }
        deviceChanged = callback
    }

    /**
     * Run on the surface owner's dispatcher. [load] may suspend or switch dispatchers.
     * [upload] runs on the original dispatcher only while the same device is still current.
     * A surface-only change does not invalidate device resources.
     */
    suspend fun <T> loadResource(load: suspend () -> T, upload: (T) -> Unit) {
        check(state != State.CLOSED) { "Session is closed" }
        val generation = host.deviceGeneration
        val data = coroutineScope {
            val job = coroutineContext.job
            loads.add(job)
            try {
                load()
            } finally {
                loads.remove(job)
            }
        }

        currentCoroutineContext().ensureActive()
        if (state == State.CLOSED || generation != host.deviceGeneration) {
            throw CancellationException("The destination device is no longer available")
        }
        upload(data)
    }

    /**
     * Starts delivery once. A manual session waits for [frame] calls.
     */
    fun start() {
        check(state != State.CLOSED) { "Session is closed" }
        if (state != State.NEW) return
        checkNotNull(render) { "Set a frame callback before starting the session" }

        state = State.RUNNING
        if (scheduler == null) return

        try {
            val handle = scheduler.schedule(::tick)
            // A synchronous scheduler can run the first callback before returning its subscription.
            if (state == State.CLOSED) handle.close() else subscription = handle
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    /**
     * Advances a manual session using the same clock contract as [FrameScheduler.Callback].
     */
    fun frame(timeNanos: Long) {
        check(scheduler == null) { "The host already schedules frames" }
        check(state == State.RUNNING || state == State.PAUSED) { "Session is not running" }
        tick(timeNanos)
    }

    /**
     * Suspends drawing and discards the previous timestamp without creating another subscription.
     */
    fun pause() {
        if (state == State.RUNNING) {
            state = State.PAUSED
            hasPreviousFrame = false
        }
    }

    /**
     * Resumes drawing with a zero delta on the next available frame.
     */
    fun resume() {
        if (state == State.PAUSED) state = State.RUNNING
    }

    private fun tick(timeNanos: Long) {
        if (state == State.CLOSED) return
        check(!drawing) { "Recursive frame delivery" }

        drawing = true
        try {
            if (!drawable) {
                hasPreviousFrame = false
                host.onIdle()
                return
            }

            host.beginFrame()
            try {
                // Opening a desktop frame can dispatch resize, pause or close events.
                if (!drawable) {
                    hasPreviousFrame = false
                    return
                }

                val current = host.deviceGeneration
                if (current != deviceGeneration) {
                    val previous = deviceGeneration
                    deviceGeneration = current
                    hasPreviousFrame = false
                    deviceChanged?.invoke(previous, current)
                    if (!drawable) return
                }

                frame.width = host.width
                frame.height = host.height
                frame.surfaceGeneration = host.surfaceGeneration
                frame.deviceGeneration = current
                val elapsed = if (hasPreviousFrame) timeNanos - frame.timeNanos else 0L
                require(elapsed >= 0L) { "Frame timestamps must be monotonic" }
                frame.deltaSeconds = elapsed / NANOS_PER_SECOND
                frame.timeNanos = timeNanos
                hasPreviousFrame = true
                checkNotNull(render).invoke(frame)
            } finally {
                host.endFrame()
            }
            completedFrames++
        } catch (failure: Throwable) {
            close()
            throw failure
        } finally {
            drawing = false
        }
    }

    override fun close() {
        if (state == State.CLOSED) return
        state = State.CLOSED
        render = null
        deviceChanged = null
        // Cancelling a suspended load can remove it from the set immediately.
        if (loads.isNotEmpty()) loads.toList().forEach { it.cancel() }
        val handle = subscription
        subscription = null
        handle?.close()
    }

    companion object {

        private const val NANOS_PER_SECOND = 1_000_000_000.0

        /**
         * Awaits host initialization. Omit [scheduler] to drive the session manually.
         */
        suspend fun create(host: SurfaceHost, scheduler: FrameScheduler? = null): ArcSession {
            host.prepare()
            return ArcSession(host, scheduler)
        }
    }
}
