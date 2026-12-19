package arc

import arc.graphics.RenderFrame
import arc.window.SurfaceHost

internal class SessionFrame : RenderFrame {

    override var timeNanos = 0L
    override var deltaSeconds = 0.0
    override var width = 0
    override var height = 0
    override var surfaceGeneration = 0L
    override var deviceGeneration = 0L

    fun update(host: SurfaceHost, current: Long, now: Long, hasPreviousFrame: Boolean) {
        width = host.width
        height = host.height
        surfaceGeneration = host.surfaceGeneration
        deviceGeneration = current
        val elapsed = if (hasPreviousFrame) now - timeNanos else 0L
        require(elapsed >= 0L) { "Frame timestamps must be monotonic" }
        deltaSeconds = elapsed / NANOS_PER_SECOND
        timeNanos = now
    }

    private companion object {

        const val NANOS_PER_SECOND = 1_000_000_000.0
    }
}
