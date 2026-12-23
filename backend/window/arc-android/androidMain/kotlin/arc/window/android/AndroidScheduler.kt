package arc.window.android

import android.view.Choreographer
import arc.FrameScheduler

/**
 * Created and closed on the render looper.
 */
internal class AndroidScheduler : FrameScheduler {

    override fun schedule(callback: FrameScheduler.Callback): AutoCloseable {
        val clock = Choreographer.getInstance()
        var active = true
        val listener = object : Choreographer.FrameCallback {

            override fun doFrame(frameTimeNanos: Long) {
                if (!active) return
                callback.onFrame(frameTimeNanos)
                if (active) clock.postFrameCallback(this)
            }
        }
        clock.postFrameCallback(listener)
        return AutoCloseable {
            active = false
            clock.removeFrameCallback(listener)
        }
    }
}
