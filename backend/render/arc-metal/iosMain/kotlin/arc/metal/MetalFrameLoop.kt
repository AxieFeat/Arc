package arc.metal

import arc.FrameScheduler

/**
 * The drawable and pass belong to a single view callback. Keep this state independent of Metal objects so
 * cancellation, failed encoding and reentrant callbacks have the same ordering on every supported device.
 */
internal class MetalFrameLoop<Pass : Any, Drawable : Any, Buffer : Any, Encoder : Any>(
    private val setPaused: (Boolean) -> Unit,
    private val createBuffer: () -> Buffer,
    private val createEncoder: (Buffer, Pass) -> Encoder,
    private val endEncoding: (Encoder) -> Unit,
    private val submit: (Buffer, Drawable) -> Unit
) : FrameScheduler, AutoCloseable {

    private class Registration(callback: FrameScheduler.Callback) : FrameScheduler.Callback by callback

    private var registration: FrameScheduler.Callback? = null
    private var delivering = false
    private var consumed = false
    private var pass: Pass? = null
    private var drawable: Drawable? = null
    private var buffer: Buffer? = null
    private var encoder: Encoder? = null

    var closed = false
        private set

    val available get() = !closed && pass != null && drawable != null

    val encoding get() = encoder != null

    val activeEncoder get() = checkNotNull(encoder) { "Open a Metal frame before encoding commands" }

    override fun schedule(callback: FrameScheduler.Callback): AutoCloseable {
        check(!closed && registration == null) { "Metal frame delivery is closed or already scheduled" }
        val current = Registration(callback)
        registration = current
        try {
            setPaused(false)
        } catch (failure: Throwable) {
            registration = null
            try {
                setPaused(true)
            } catch (cleanup: Throwable) {
                if (failure !== cleanup) failure.addSuppressed(cleanup)
            }
            throw failure
        }

        // Cancellation is per registration, not per callback object: the same callback may be rescheduled.
        return AutoCloseable {
            if (registration === current) {
                registration = null
                setPaused(true)
            }
        }
    }

    inline fun deliver(acquirePass: () -> Pass?, acquireDrawable: () -> Drawable?, timeNanos: () -> Long) {
        val frame = registration ?: return
        if (delivering) return

        delivering = true
        try {
            pass = acquirePass()
            if (pass != null) drawable = acquireDrawable()
            if (registration === frame) frame.onFrame(timeNanos())
            check(encoder == null) { "A Metal frame must end before its view callback returns" }
        } catch (failure: Throwable) {
            val unfinished = encoder
            if (unfinished != null) {
                // Abandon an incomplete buffer, never present it. Preserve the callback failure if cleanup also fails.
                try {
                    endEncoding(unfinished)
                } catch (cleanup: Throwable) {
                    if (failure !== cleanup) failure.addSuppressed(cleanup)
                }
            }
            throw failure
        } finally {
            encoder = null
            buffer = null
            drawable = null
            pass = null
            consumed = false
            delivering = false
        }
    }

    fun begin() {
        check(available && !consumed) { "No available Metal drawable or the frame has already been opened" }
        val commands = createBuffer()
        val active = createEncoder(commands, checkNotNull(pass))
        buffer = commands
        encoder = active
        consumed = true
    }

    fun end() {
        val active = activeEncoder
        val commands = checkNotNull(buffer)
        val target = checkNotNull(drawable)
        // Do not retry an encoder end or submission that throws after reaching the driver.
        encoder = null
        buffer = null
        endEncoding(active)
        submit(commands, target)
    }

    override fun close() {
        if (closed) return
        check(encoder == null) { "Finish the open Metal frame before closing the surface" }
        closed = true
        registration = null
        setPaused(true)
    }
}
