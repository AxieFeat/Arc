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
    fun retriesFailedPageAllocation() = runTest {
        val host = recordingHost()
        val renderer = renderer(host)
        val scene = FloatArray(4)
        try {
            renderer.begin()
            renderer.triangles(0, 1, 1, scene)
            scene[0] = 1f
            host.failNextGroup()
            assertFails { renderer.triangles(0, 1, 1, scene) }
            renderer.triangles(0, 1, 1, scene)
            renderer.end()
            assertEquals(1, host.discardedBuffers)
            assertEquals(3, host.buffers)
            assertEquals(2, host.groups)
            assertEquals(0, host.sceneWord(0, 0))
            assertEquals(1f.toRawBits(), host.sceneWord(1, 0))
        } finally {
            renderer.close()
        }
    }

    @Test
    fun boundsPagedSceneResources() = runTest {
        val host = recordingHost()
        val renderer = renderer(host)
        val values = FloatArray(4)
        val scenes = 128
        try {
            repeat(2) {
                renderer.begin()
                for (i in 0 until scenes) {
                    values[0] = i.toFloat()
                    renderer.triangles(0, 1, 1, values)
                }
                renderer.end()
            }
            assertEquals(8, host.buffers)
            assertEquals(8, host.groups)
            assertEquals(scenes, host.writes)
            assertEquals(scenes * 2, host.draws)
            repeat(scenes * 2) { i -> assertEquals((i % scenes).toFloat().toRawBits(), host.sceneWord(i, 0)) }
        } finally {
            renderer.close()
        }
    }

    @Test
    fun reusesPagesAcrossUniqueFrames() = runTest {
        val host = recordingHost()
        val renderer = renderer(host)
        val values = FloatArray(4)
        val frames = 300
        val scenes = 128
        try {
            for (frame in 0 until frames) {
                renderer.begin()
                values[1] = frame.toFloat()
                for (i in 0 until scenes) {
                    values[0] = i.toFloat()
                    renderer.triangles(0, 1, 1, values)
                }
                renderer.end()
            }
            assertEquals(8, host.buffers)
            assertEquals(8, host.groups)
            assertEquals(0, host.discardedBuffers)
            assertEquals(frames * scenes, host.writes)
            assertEquals(frames, host.submitted)
            for (i in 0 until frames * scenes) {
                assertEquals((i % scenes).toFloat().toRawBits(), host.sceneWord(i, 0))
                assertEquals((i / scenes).toFloat().toRawBits(), host.sceneWord(i, 1))
            }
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
