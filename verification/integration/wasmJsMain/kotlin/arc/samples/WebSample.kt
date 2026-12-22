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

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal class WebSample : AutoCloseable {

    private val page = createPage(::contextLost, ::restore)
    private val scope = MainScope()
    private val scene = PortableScene(page.sample != "S38")
    private val colors by lazy { IntArray(scene.instances) { 0xff50c800.toInt() or (it and 255) } }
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
        val program = if (page.compute && scene.forest) {
            CanvasProgram.computedColors(
                vertices = scene.vertices,
                instanceCount = scene.instances,
                image = page.image,
                vertex = WEB_VERTEX,
                fragment = WEB_FRAGMENT,
                compute = TREE_COLORS,
            )
        } else {
            CanvasProgram(scene.vertices, colors, page.image, WEB_VERTEX, WEB_FRAGMENT)
        }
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
