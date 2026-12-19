@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.window.canvas

@Suppress("UnusedParameter", "LongMethod") // JavaScript reads the parameters by name inside the js expression.
internal fun listen(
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
