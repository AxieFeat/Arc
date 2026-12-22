@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.CanvasProgram
import kotlinx.coroutines.await
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

internal class CanvasStagingTest {

    @Test
    fun releasesInputsBeforeClose() = runTest {
        val host = recordingHost()
        val renderer = create(host)
        try {
            host.awaitUploadRelease().await()
            assertEquals(1, host.listening)
            renderer.begin()
            renderer.triangles(0, 1, 1, FloatArray(4))
            renderer.end()
            assertEquals(1, host.draws)
        } finally {
            renderer.close()
        }
        assertEquals(0, host.listening)
        assertEquals(1, host.destroyed)
    }

    private suspend fun create(host: RecordingHost) = createRenderer(
        host.canvas, CanvasProgram(FloatArray(4), intArrayOf(-1), image(), "vertex", "fragment"), ::error, host.platform
    )
}

private fun image(): JsAny = js("({width:1, height:1})")
