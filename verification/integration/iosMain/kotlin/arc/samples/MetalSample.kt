@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package arc.samples

import arc.ArcSession
import arc.input.TouchControls
import arc.metal.MetalSurface
import arc.window.Contact
import arc.window.ContactPhase
import arc.window.SafeArea
import arc.window.WindowEvents
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import platform.Metal.MTLTextureProtocol
import platform.MetalKit.MTKView

/**
 * SwiftUI owns one sample for the lifetime of the represented MTKView.
 */
@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
class MetalSample(private val view: MTKView, forest: Boolean, image: MTLTextureProtocol) {

    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private val host = MetalSurface(view)
    private val events = WindowEvents()
    private val scene = PortableScene(forest)
    private val pipeline = host.pipeline("arcVertex", "arcFragment")
    private val vertices = host.buffer(scene.vertices)
    private val texture = image
    private var insets = SafeArea()
    private val controls = TouchControls(events, 60f) {
        (view.bounds.useContents { size.width.toFloat() } + insets.left - insets.right) / 2f
    }
    private var session: ArcSession? = null
    private var paused = false
    private var closed = false

    init {
        scope.launch {
            val frames = ArcSession.create(host, host)
            session = frames
            frames.onFrame {
                events.drain()
                scene.step(controls.read(), it.deltaSeconds)
                if (forest) scene.parameters[2] += it.deltaSeconds.toFloat() * 0.12f
                draw()
            }
            frames.start()
            if (paused) setPaused(true)
        }
    }

    private fun draw() {
        host.bind(pipeline, vertices, texture)
        scene.draw(host::triangles)
    }

    fun safeArea(left: Float, top: Float, right: Float, bottom: Float) {
        insets = SafeArea(left, top, right, bottom)
    }

    fun contact(id: Long, phase: Int, x: Float, y: Float, nanos: Long) {
        if (closed || paused || phase !in ContactPhase.entries.indices) return
        events.enqueue(Contact(id, ContactPhase.entries[phase], x, y, events.nextSequence(), nanos, 1))
    }

    fun setPaused(value: Boolean) {
        if (closed) return
        paused = value
        view.paused = value
        if (value) {
            session?.pause()
            events.drain()
            controls.reset()
        } else session?.resume()
    }

    fun close() {
        if (closed) return
        closed = true
        scope.cancel()
        session?.close()
        session = null
        controls.close()
        events.close()
        host.close()
    }
}
