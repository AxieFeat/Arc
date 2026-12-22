package arc.samples

import arc.FrameScheduler

/**
 * The desktop host dispatches ticks on the same thread that owns the graphics context.
 */
internal class DesktopScheduler : FrameScheduler {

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
