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

/** Pointer coordinates use CSS pixels. The drawing buffer follows the physical viewport. */
@Suppress("MagicNumber")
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

    @Suppress("LongParameterList")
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

private external interface BrowserInput : JsAny {

    val visible: Boolean
    val width: Float
    val pixelsX: Int
    val pixelsY: Int
    val horizontal: Float
    val vertical: Float
    val dx: Float
    val dy: Float

    fun resize(w: Int, h: Int)
    fun request(callback: (Double) -> Unit)
    fun cancel()
    fun clear()
    fun close()
}

@Suppress("UnusedParameter", "LongMethod")
private fun listen(
    canvas: JsAny,
    contact: (Int, Int, Float, Float, Double, Boolean) -> Unit,
    focus: (Boolean, Double) -> Unit
): BrowserInput = js("""{
    const controller = new AbortController();
    const on = (target, key, fn) => target.addEventListener(key, fn, {signal: controller.signal});
    const keys = new Set();
    let bounds = canvas.getBoundingClientRect();
    const observer = new ResizeObserver(() => { bounds = canvas.getBoundingClientRect(); });
    observer.observe(canvas);
    let dx = 0, dy = 0, drag = null, handle = null, tick = null;
    const locked = () => document.pointerLockElement === canvas;
    const reset = () => {
        dx = dy = 0;
        drag = null;
        keys.clear();
        focus(false, performance.now());
    };
    on(window, 'blur', reset);
    on(canvas, 'blur', reset);
    on(canvas, 'focus', () => focus(true, performance.now()));
    const schedule = () => {
        if (tick && handle === null && !document.hidden) handle = requestAnimationFrame(frame);
    };
    const frame = time => {
        handle = null;
        tick(time);
        schedule();
    };
    on(document, 'visibilitychange', () => {
        if (!document.hidden) {
            schedule();
            return;
        }
        reset();
        if (handle !== null) {
            cancelAnimationFrame(handle);
            handle = null;
            // Deliver focus loss and invalidate the frame clock before suspending.
            tick(performance.now());
        }
    });
    on(document, 'pointerlockchange', () => { if (!locked()) reset(); });
    on(document, 'pointerlockerror', () => { canvas.dataset.pointer = 'drag'; });
    on(canvas, 'keydown', e => {
        if (!document.hidden && !e.isComposing && /^(Key[WASD])$/.test(e.code)) {
            keys.add(e.code);
            e.preventDefault();
        }
    });
    on(window, 'keyup', e => keys.delete(e.code));
    ['pointerdown', 'pointermove', 'pointerup', 'pointercancel'].forEach((name, phase) => {
        on(canvas, name, e => {
            if (phase === 0) {
                canvas.focus({preventScroll:true});
                if (!locked()) canvas.setPointerCapture(e.pointerId);
            }
            if (e.pointerType !== 'mouse') {
                const rect = canvas.getBoundingClientRect();
                contact(e.pointerId, phase, e.clientX - rect.left, e.clientY - rect.top, e.timeStamp, e.pointerType === 'pen');
                return;
            }
            if (phase === 0 && !locked()) {
                drag = e.pointerId;
                try {
                    const pending = canvas.requestPointerLock();
                    if (pending) pending.catch(() => { canvas.dataset.pointer = 'drag'; });
                } catch (_) { canvas.dataset.pointer = 'drag'; }
            }
            if (phase === 1 && (locked() || drag === e.pointerId)) {
                dx += e.movementX;
                dy += e.movementY;
            }
            if (phase >= 2) drag = null;
        });
    });
    return {
        get visible() { return !document.hidden && canvas.isConnected; },
        get width() { return bounds.width; },
        get pixelsX() { return Math.round(bounds.width * devicePixelRatio); },
        get pixelsY() { return Math.round(bounds.height * devicePixelRatio); },
        get horizontal() { return Number(keys.has('KeyD')) - Number(keys.has('KeyA')); },
        get vertical() { return Number(keys.has('KeyW')) - Number(keys.has('KeyS')); },
        get dx() { return dx; },
        get dy() { return dy; },
        clear() { dx = dy = 0; },
        resize(w,h) { canvas.width = w; canvas.height = h; },
        request(callback) {
            tick = callback;
            schedule();
        },
        cancel() {
            if (handle !== null) cancelAnimationFrame(handle);
            handle = tick = null;
        },
        close() {
            this.cancel();
            observer.disconnect();
            controller.abort();
            if (locked()) document.exitPointerLock();
        }
    };
}""")
