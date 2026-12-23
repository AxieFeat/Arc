@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.window.canvas

import arc.FrameScheduler
import arc.graphics.CanvasRenderer
import arc.window.Contact
import arc.window.ContactDevice
import arc.window.ContactPhase
import arc.window.FocusEvent
import arc.window.SurfaceHost
import arc.window.WindowEvents

/**
 * Pointer coordinates use CSS pixels. The drawing buffer follows the physical viewport.
 */
@Suppress("MagicNumber") // Numeric event codes are shared with the JavaScript listener.
class CanvasHost(val canvas: JsAny) : SurfaceHost, FrameScheduler, AutoCloseable {

    val events = WindowEvents()
    private val input = listen(canvas, ::contact, ::focus)
    private var renderer: CanvasRenderer? = null
    private var scheduled = false
    private var closed = false

    override val isAvailable get() = !closed && renderer != null && input.visible
    override var width = 0
        private set
    override var height = 0
        private set
    override var surfaceGeneration = 0L
        private set
    override var deviceGeneration = 0L
        private set

    val logicalWidth get() = input.width
    val horizontal get() = input.horizontal
    val vertical get() = input.vertical
    val deltaX get() = input.dx
    val deltaY get() = input.dy

    fun replace(value: CanvasRenderer?) {
        check(!closed)
        renderer?.close()
        renderer = value
        if (value != null) deviceGeneration++
    }

    @Suppress("LongParameterList") // The browser callback delivers the complete input event.
    private fun contact(id: Int, phase: Int, x: Float, y: Float, time: Double, pen: Boolean) {
        val device = if (pen) ContactDevice.PEN else ContactDevice.TOUCH
        events.enqueue(Contact(id.toLong(), ContactPhase.entries[phase], x, y, events.nextSequence(), nanos(time), 1, device))
    }

    private fun focus(value: Boolean, time: Double) {
        events.enqueue(FocusEvent(value, events.nextSequence(), nanos(time), 1))
    }

    override fun schedule(callback: FrameScheduler.Callback): AutoCloseable {
        check(!scheduled && !closed)
        scheduled = true
        input.request { time ->
            val w = input.pixelsX
            val h = input.pixelsY
            if (width != w || height != h) {
                width = w
                height = h
                input.resize(w, h)
                surfaceGeneration++
            }
            events.drainAutomatically()
            callback.onFrame(nanos(time))
            input.clear()
        }

        var active = true
        return AutoCloseable {
            if (active) {
                active = false
                scheduled = false
                input.cancel()
            }
        }
    }

    override fun beginFrame() = checkNotNull(renderer).begin()

    override fun endFrame() = checkNotNull(renderer).end()

    override fun close() {
        if (closed) return
        closed = true
        input.close()
        events.close()
        renderer?.close()
        renderer = null
    }

    private fun nanos(time: Double) = (time * 1_000_000).toLong()
}
