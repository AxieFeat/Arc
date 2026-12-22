@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val FRAME_FORMAT = "rgba8unorm"

internal class CanvasBindingsTest {

    @Test
    fun replacementTakesOwnership() {
        val bindings = canvasBindings()
        val canvas = context()
        val otherCanvas = context()
        val first = device()
        val second = device()
        bindings.configure(canvas, first, FRAME_FORMAT)
        bindings.configure(otherCanvas, first, FRAME_FORMAT)
        bindings.configure(canvas, second, FRAME_FORMAT)
        assertFalse(bindings.owns(canvas, first))
        assertTrue(bindings.owns(canvas, second))

        bindings.release(canvas, first)
        assertEquals(0, canvas.releases)
        assertTrue(bindings.owns(otherCanvas, first))
        bindings.release(canvas, second)
        bindings.release(canvas, second)
        assertEquals(1, canvas.releases)
        assertEquals(0, otherCanvas.releases)
    }

    @Test
    fun preservesExternalDevice() {
        val bindings = canvasBindings()
        val canvas = context()
        val first = device()
        bindings.configure(canvas, first, FRAME_FORMAT)
        canvas.replaceExternally(device())
        assertFalse(bindings.owns(canvas, first))
        bindings.release(canvas, first)
        assertFalse(bindings.owns(canvas, first))
        assertEquals(0, canvas.releases)
    }

    @Test
    fun tracksManagedReplacements() {
        val bindings = canvasBindings()
        val canvas = context()
        canvas.hideConfigurationQuery()
        val first = device()
        val second = device()
        bindings.configure(canvas, first, FRAME_FORMAT)
        bindings.configure(canvas, second, FRAME_FORMAT)
        assertFalse(bindings.owns(canvas, first))
        assertTrue(bindings.owns(canvas, second))
        bindings.release(canvas, first)
        assertEquals(0, canvas.releases)
        bindings.release(canvas, second)
        assertEquals(1, canvas.releases)
    }
}

private fun device(): JsAny = js("({})")

private fun context(): FakeContext = js("""({
    releases:0,
    configure(configuration) { this.configuration = configuration; },
    getConfiguration() { return this.configuration; },
    hideConfigurationQuery() { this.getConfiguration = undefined; },
    unconfigure() { this.configuration = null; ++this.releases; },
    replaceExternally(device) { this.configuration = {device}; }
})""")

private external interface FakeContext : JsAny {

    val releases: Int

    fun hideConfigurationQuery()

    fun replaceExternally(device: JsAny)
}
