package arc.samples

import arc.FrameScheduler
import arc.window.SurfaceHost
import kotlinx.coroutines.yield

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
abstract class ArcSessionFixture {

    protected class Host : SurfaceHost {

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
        var onEnd: (() -> Unit)? = null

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
            onEnd?.invoke()
        }
    }

    protected class Scheduler : FrameScheduler {

        private var scheduled: FrameScheduler.Callback? = null
        val callback: FrameScheduler.Callback
            get() = checkNotNull(scheduled)

        var subscriptions = 0
        var cancellations = 0

        override fun schedule(callback: FrameScheduler.Callback): AutoCloseable {
            scheduled = callback
            subscriptions++
            return AutoCloseable { cancellations++ }
        }
    }
}
