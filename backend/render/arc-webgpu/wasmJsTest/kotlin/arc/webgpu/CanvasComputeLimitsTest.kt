@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.CanvasProgram
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

private const val COUNT = 65
private const val COLOR_BYTES = COUNT * 4
private const val BUFFER_LIMIT = "buffer limit"
private const val VERTEX = "vertex"
private const val FRAGMENT = "fragment"

internal class CanvasComputeLimitsTest {

    @Test
    fun validatesGeneratedInputs() {
        val image = recordingHost().image
        assertFailsWith<IllegalArgumentException> { generated(image, 0) }
        assertFailsWith<IllegalArgumentException> { generated(image, -1) }
        assertFailsWith<IllegalArgumentException> { CanvasProgram.computedColors(FloatArray(4), 1, image, VERTEX, FRAGMENT, "  ") }
        assertFailsWith<IllegalArgumentException> { CanvasProgram.computedColors(FloatArray(3), 1, image, VERTEX, FRAGMENT, "kernel") }
        assertFailsWith<IllegalArgumentException> { CanvasProgram(FloatArray(4), IntArray(0), image, VERTEX, FRAGMENT) }
        val program = generated(image, Int.MAX_VALUE)
        assertEquals(Int.MAX_VALUE, program.instanceCount)
        assertTrue(program.colors.isEmpty())
    }

    private suspend fun checkLimit(host: RecordingHost, program: CanvasProgram, limit: String) {
        val failure = assertFails { createRenderer(host.canvas, program, ::error, host.platform) }
        assertContains(failure.message.orEmpty(), limit)
    }

    @Test
    fun rejectsOversizedGpuStreams() = runTest {
        val host = recordingHost()
        val program = generated(host.image, COUNT)
        host.limitStreams(COLOR_BYTES - 1, COLOR_BYTES, 2)
        checkLimit(host, program, BUFFER_LIMIT)
        host.limitStreams(COLOR_BYTES, COLOR_BYTES - 1, 2)
        checkLimit(host, program, "storage binding limit")
        host.limitStreams(COLOR_BYTES, COLOR_BYTES, 1)
        checkLimit(host, program, "dispatch limit")
        host.limitStreams(Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE)
        checkLimit(host, generated(host.image, Int.MAX_VALUE), BUFFER_LIMIT)
        assertEquals(4, host.destroyed)
        assertEquals(0, host.submitted)
        assertEquals(0, host.unconfigured)
    }

    @Test
    fun checksCpuStreamLimits() = runTest {
        val host = recordingHost()
        val cpu = CanvasProgram(FloatArray(4), IntArray(COUNT), host.image, VERTEX, FRAGMENT, compute = "")
        val small = CanvasProgram(FloatArray(4), intArrayOf(-1), host.image, VERTEX, FRAGMENT)
        host.limitStreams(8, 4, 1)
        checkLimit(host, small, BUFFER_LIMIT)
        host.limitStreams(COLOR_BYTES, 4, 1)
        createRenderer(host.canvas, cpu, ::error, host.platform).use { renderer ->
            val constants = FloatArray(4)
            renderer.begin()
            assertFails { renderer.triangles(0, 1, COUNT + 1, constants) }
            renderer.triangles(0, 1, COUNT, constants)
            renderer.end()
            assertEquals(1, host.draws)
        }
    }

    private fun generated(image: JsAny, count: Int) = CanvasProgram.computedColors(FloatArray(4), count, image, VERTEX, FRAGMENT, "kernel")
}
