@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.samples

import arc.ArcSession
import arc.graphics.CanvasProgram
import arc.graphics.CanvasRenderer
import arc.input.CameraActions
import arc.input.TouchControls
import arc.webgl.webGL
import arc.webgpu.webGPU
import arc.window.canvas.CanvasHost
import korlibs.math.geom.Vector2F
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.await
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.js.Promise

fun main() {
    var running: WebSample? = null
    lifecycle { start ->
        running?.close()
        running = if (start) WebSample() else null
    }
}

@Suppress("MagicNumber")
private class WebSample : AutoCloseable {

    private val page = createPage(::contextLost, ::restore)
    private val scope = MainScope()
    private val scene = PortableScene(page.sample != "S38")
    private val colors = IntArray(scene.instances) { 0xff50c800.toInt() or (it and 255) }
    private var host: CanvasHost? = null
    private var controls: TouchControls? = null
    private var session: ArcSession? = null
    private var renderer: CanvasRenderer? = null
    private var closed = false
    private var reason = ""

    init {
        scope.launch {
            var stage = "Asset"
            try {
                page.load().await()
                stage = "Graphics"
                val driver = select()
                val canvas = CanvasHost(page.canvas)
                host = canvas
                val touch = TouchControls(canvas.events, 60f) { canvas.logicalWidth / 2f }
                controls = touch
                attach(driver)
                val frames = ArcSession.create(canvas, canvas)
                session = frames
                frames.onFrame {
                    val input = touch.read()
                    val move = input.move + Vector2F(canvas.horizontal, canvas.vertical)
                    val look = input.look + Vector2F(canvas.deltaX, canvas.deltaY)
                    val axes = if (move.lengthSquared > 1f) move.normalized else move
                    scene.step(CameraActions(axes, look, input.captured || look.lengthSquared > 0f), it.deltaSeconds)
                    scene.draw(checkNotNull(renderer)::triangles)
                }
                frames.start()
            } catch (failure: CancellationException) {
                throw failure
            } catch (failure: Throwable) {
                fail("$stage · ${failure.message}")
            }
        }
    }

    private fun gl() = webGL(page.canvas, CanvasProgram(scene.vertices, colors, page.image, webVertex, PORTABLE_FRAGMENT))

    private suspend fun select(): CanvasRenderer {
        if (page.backend == "webgl") return gl()
        require(page.backend == "auto" || page.backend == "webgpu")
        val kernel = if (page.compute && scene.forest) TREE_COLORS else null
        val program = CanvasProgram(scene.vertices, colors, page.image, WEB_VERTEX, WEB_FRAGMENT, kernel)
        return try {
            webGPU(page.canvas, program, ::deviceLost)
        } catch (failure: CancellationException) {
            throw failure
        } catch (failure: Throwable) {
            if (page.backend == "webgpu") throw failure
            reason = " · ${failure.message}"
            page.replace()
            gl()
        }
    }

    private fun attach(driver: CanvasRenderer) {
        renderer = driver
        checkNotNull(host).replace(driver)
        page.status("${page.sample} · ${driver.driver}$reason")
    }

    private fun contextLost() {
        if (closed) return
        host?.replace(null)
        renderer = null
        controls?.reset()
        page.status("WebGL2 context lost · waiting for restoration or restart")
    }

    private fun restore() {
        if (closed || host == null || renderer != null) return
        try {
            attach(gl())
        } catch (failure: Throwable) {
            fail("Restore · ${failure.message}")
        }
    }

    private fun deviceLost(message: String) {
        if (!closed) fail("WebGPU · $message · restart")
    }

    private fun fail(message: String) {
        page.status(message)
        close()
    }

    override fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        session?.close()
        controls?.close()
        host?.close()
        page.close()
    }
}

private external interface Page : JsAny {

    val sample: String
    val backend: String
    val compute: Boolean
    val canvas: JsAny
    val image: JsAny

    fun load(): Promise<JsAny>
    fun replace()
    fun status(text: String)
    fun close()
}

@Suppress("UnusedParameter")
private fun lifecycle(change: (Boolean) -> Unit): Unit = js("""{
    if (document.getElementById('arc')) {
        document.getElementById('restart').onclick = () => change(true);
        window.addEventListener('pagehide', () => change(false));
        window.addEventListener('pageshow', event => { if (event.persisted) change(true); });
        change(true);
    }
}""")

@Suppress("UnusedParameter")
private fun createPage(lost: () -> Unit, restore: () -> Unit): Page = js("""{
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
