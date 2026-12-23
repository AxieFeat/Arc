@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.CanvasProgram
import arc.graphics.CanvasRenderer
import kotlinx.coroutines.await
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val VERTEX_SOURCE = "@vertex fn main(@location(0) point: vec4f) -> @builtin(position) vec4f { return point; }"
private const val RED_FRAGMENT = "@fragment fn main() -> @location(0) vec4f { return vec4f(1,0,0,1); }"

internal class CanvasDeviceLossTest {

    private val white = floatArrayOf(1f, 1f, 1f, 1f)

    @Test
    fun discardsLostDeviceFrame() = runTest {
        val host = colorReadback(1)
        val program = program(host)
        val messages = mutableListOf<String>()
        var duringLoss: () -> Unit = {}
        var callbackDrew = true
        val previous = webGPU(host.canvas, program) {
            messages.add(it)
            duringLoss()
        }
        try {
            val loss = deviceLossProbe(host.device)
            duringLoss = { callbackDrew = runCatching { previous.triangles(0, 3, 1, white) }.isSuccess }
            previous.begin()
            loss.destroy().await()
            assertFalse(callbackDrew)
            assertEquals(1, messages.size)
            checkLost(previous)
            assertEquals(0, loss.nativeCalls)

            webGPU(host.canvas, program, ::error).use { current ->
                current.begin()
                previous.close()
                finishRed(current, host)
            }
        } finally {
            previous.close()
        }
        assertEquals(1, messages.size)
    }

    @Test
    fun preservesReplacementOnLoss() = runTest {
        val host = colorReadback(1)
        val program = program(host)
        val messages = mutableListOf<String>()
        val previous = webGPU(host.canvas, program) { messages.add(it) }
        try {
            val loss = deviceLossProbe(host.device)
            previous.begin()
            webGPU(host.canvas, program, ::error).use { current ->
                current.begin()
                loss.destroy().await()
                assertTrue(messages.isEmpty(), "A superseded device must not notify the replacement's host")
                checkLost(previous)
                assertEquals(0, loss.nativeCalls)
                previous.close()
                finishRed(current, host)
            }
        } finally {
            previous.close()
        }
    }

    private fun program(host: ColorReadback): CanvasProgram {
        val vertices = floatArrayOf(-1f, -1f, 0f, 1f, 3f, -1f, 0f, 1f, -1f, 3f, 0f, 1f)
        return CanvasProgram(vertices, intArrayOf(-1), host.image, VERTEX_SOURCE, RED_FRAGMENT)
    }

    private fun checkLost(renderer: CanvasRenderer) {
        assertFails { renderer.triangles(0, 3, 1, white) }
        assertFails { renderer.end() }
        val failure = assertFails { renderer.begin() }
        assertContains(failure.message.orEmpty(), "WebGPU device lost")
    }

    private suspend fun finishRed(renderer: CanvasRenderer, host: ColorReadback) {
        renderer.triangles(0, 3, 1, white)
        renderer.end()
        host.checkColors().await()
    }
}
