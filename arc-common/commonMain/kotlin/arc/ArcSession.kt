package arc

import arc.graphics.RenderFrame
import arc.window.SurfaceHost

/**
 * Runs one scene on the surface owner's thread. A session owns its subscription, while the
 * application owns the host, scene and graphics resources. All calls must be serialized.
 */
class ArcSession private constructor(
    private val host: SurfaceHost,
    private val scheduler: FrameScheduler?
) : AutoCloseable {

    private enum class State {

        NEW,
        RUNNING,
        PAUSED,
        CLOSED
    }

    private val frame = SessionFrame()
    private val frameEnd = AutoCloseable { host.endFrame() }
    private var state = State.NEW
    private var subscription: AutoCloseable? = null
    private var render: ((RenderFrame) -> Unit)? = null
    private var deviceChanged: ((Long, Long) -> Unit)? = null
    private var deviceGeneration = host.deviceGeneration
    private val loads = SessionLoads(host)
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
     *
     * @param callback Drawing operation invoked for each active frame.
     */
    fun onFrame(callback: (RenderFrame) -> Unit) {
        check(state == State.NEW) { "Set the frame callback before starting the session" }
        render = callback
    }

    /**
     * Requests a reload of owner-managed resources before drawing on a replacement device.
     * The callback receives the previous and current device generations.
     *
     * @param callback Handler receiving the previous and current device generations.
     */
    fun onDeviceChanged(callback: (previous: Long, current: Long) -> Unit) {
        check(state == State.NEW) { "Set a device callback before starting the session" }
        deviceChanged = callback
    }

    /**
     * Run on the surface owner's dispatcher. [load] may suspend or switch dispatchers.
     * [upload] runs on the original dispatcher only while the same device is still current.
     * A surface-only change does not invalidate device resources.
     *
     * @param T Type of the loaded data.
     * @param load Suspending operation that loads resource data.
     * @param upload Operation that publishes the loaded data on the render thread.
     */
    suspend fun <T> loadResource(load: suspend () -> T, upload: (T) -> Unit) {
        check(state != State.CLOSED) { "Session is closed" }
        loads.submit(load, upload)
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
     *
     * @param timeNanos Frame timestamp in nanoseconds.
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
            frameEnd.use {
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

                frame.update(host, current, timeNanos, hasPreviousFrame)
                hasPreviousFrame = true
                checkNotNull(render).invoke(frame)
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
        loads.close()
        val handle = subscription
        subscription = null
        handle?.close()
    }

    companion object {

        /**
         * Awaits host initialization. Omit [scheduler] to drive the session manually.
         *
         * @param host Owner of the native drawing surface.
         * @param scheduler Optional source of frame callbacks.
         *
         * @return Session prepared for the supplied host.
         */
        suspend fun create(host: SurfaceHost, scheduler: FrameScheduler? = null): ArcSession {
            host.prepare()
            return ArcSession(host, scheduler)
        }
    }
}
