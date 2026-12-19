@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.samples


fun main() {
    var running: WebSample? = null
    lifecycle { start ->
        running?.close()
        running = if (start) WebSample() else null
    }
}

@Suppress("UnusedParameter") // JavaScript reads the parameters by name inside the js expression.
private fun lifecycle(change: (Boolean) -> Unit): Unit = js("""{
    if (document.getElementById('arc')) {
        document.getElementById('restart').onclick = () => change(true);
        window.addEventListener('pagehide', () => change(false));
        window.addEventListener('pageshow', event => { if (event.persisted) change(true); });
        change(true);
    }
}""")

@Suppress("UnusedParameter") // JavaScript reads the parameters by name inside the js expression.
internal fun createPage(lost: () -> Unit, restore: () -> Unit): Page = js("""{
    const controller = new AbortController();
    const options = {signal:controller.signal};
    const query = new URLSearchParams(location.search);
    const sample = query.get('sample') || 'S38';
    const page = {
        sample,
        backend:query.get('graphics') || (sample === 'S40' ? 'auto' : 'webgl'),
        compute:query.get('compute') !== 'cpu',
        async load() {
            const response = await fetch('arc/samples/control.png', options);
            if (!response.ok) throw Error('HTTP ' + response.status);
            const bitmap = await createImageBitmap(await response.blob(), {colorSpaceConversion:'none',premultiplyAlpha:'none'});
            if (controller.signal.aborted) { bitmap.close(); throw Error('Unmounted'); }
            this.image = bitmap;
            return bitmap;
        },
        replace() {
            const old = document.getElementById('arc');
            const canvas = old.cloneNode(false);
            old.replaceWith(canvas);
            this.canvas = canvas;
            canvas.addEventListener('webglcontextlost', e => {
                e.preventDefault();
                if (this.canvas === canvas) lost();
            }, options);
            canvas.addEventListener('webglcontextrestored', () => { if (this.canvas === canvas) restore(); }, options);
        },
        status(text) {
            const output = document.getElementById('status');
            output.title = output.textContent = text;
        },
        close() { controller.abort(); if (this.image) this.image.close(); }
    };
    page.replace();
    return page;
}""")
