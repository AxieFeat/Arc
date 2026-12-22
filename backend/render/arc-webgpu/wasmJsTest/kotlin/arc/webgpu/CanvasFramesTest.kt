@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.CanvasProgram
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

internal class CanvasFramesTest {

    private suspend fun renderer(host: RecordingHost) = createRenderer(
        host.canvas, CanvasProgram(FloatArray(4), intArrayOf(-1), host.image, "vertex", "fragment"), ::error, host.platform
    )

    @Test
    fun validatesFrameBoundaries() = runTest {
        val host = recordingHost()
        val renderer = renderer(host)
        val scene = FloatArray(4)
        try {
            assertFails { renderer.end() }
            assertFails { renderer.triangles(0, 0, 0, scene) }
            renderer.begin()
            assertFails { renderer.begin() }
            renderer.triangles(0, 1, 0, scene)
            renderer.triangles(0, 0, 1, scene)
            renderer.end()
            assertFails { renderer.end() }
            assertEquals(1, host.submitted)
            assertEquals(0, host.draws)
            assertEquals(0, host.buffers)
            assertEquals(0, host.writes)
        } finally {
            renderer.close()
        }
    }

    @Test
    fun preservesRecordedSceneBytes() = runTest {
        val host = recordingHost()
        val renderer = renderer(host)
        val first = floatArrayOf(0f, 1f, 0f, 1f)
        val second = floatArrayOf(-0f, 1f, 0f, 1f)
        try {
            repeat(2) {
                renderer.begin()
                renderer.triangles(0, 1, 1, first)
                renderer.triangles(0, 1, 1, first)
                renderer.triangles(0, 1, 1, second)
                renderer.triangles(0, 1, 1, first)
                renderer.end()
            }
            assertEquals(8, host.draws)
            assertEquals(2, host.groups)
            assertEquals(2, host.writes)
            assertEquals(2 * 3, host.binds) // Three transitions in each new render pass.
            repeat(8) { i -> assertEquals(if (i % 4 == 2) Int.MIN_VALUE else 0, host.sceneWord(i, 0)) }
            renderer.begin()
            first[2] = 4f
            renderer.triangles(0, 1, 1, first)
            renderer.end()
            assertEquals(4f.toRawBits(), host.sceneWord(8, 2))
            assertEquals(0, host.sceneWord(0, 2))
        } finally {
            renderer.close()
        }
    }
}
