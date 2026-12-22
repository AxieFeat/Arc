@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import kotlinx.coroutines.await
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

internal class CanvasLifetimeTest {

    @Test
    fun releasesStagingAfterUpload() = runTest {
        val host = BrowserCanvas()
        val renderer = uploadGreen(host.calls)
        try {
            host.calls.awaitUploadRelease().await()
            renderer.begin()
            renderer.triangles(0, 3, 1, floatArrayOf(1f, 1f, 1f, 1f))
            renderer.end()
            assertTrue(host.pixel(red = 0, green = 255, blue = 0))
            assertEquals(0, host.error())
        } finally {
            renderer.close()
            host.close()
        }
    }

    private fun uploadGreen(calls: CallCounter) = webGL(calls.canvas, canvasTestProgram(testImage(red = 0, green = 255)))
}
