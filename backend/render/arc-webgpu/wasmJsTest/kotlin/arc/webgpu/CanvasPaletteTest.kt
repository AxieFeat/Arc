@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.CanvasProgram
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

internal class CanvasPaletteTest {

    @Test
    fun reusesLargerRepeatingPalette() = runTest {
        val host = recordingHost()
        val draws = 2048
        val shades = 16
        val pages = 5
        val constants = FloatArray(4)
        renderer(host).use { renderer ->
            for (frame in 0 until 3) {
                constants[1] = (frame / 2).toFloat()
                renderer.begin()
                repeat(draws) { index ->
                    constants[0] = (index % shades).toFloat()
                    renderer.triangles(0, 1, 1, constants)
                }
                renderer.end()
            }
        }
        assertEquals(pages, host.buffers)
        assertEquals(pages, host.groups)
        assertEquals(shades * 2, host.writes)
        assertEquals(draws * 3, host.binds)
        assertEquals(draws * 3, host.draws)
        repeat(draws * 3) { index ->
            assertEquals((index % shades).toFloat().toRawBits(), host.sceneWord(index, 0))
            assertEquals((index / draws / 2).toFloat().toRawBits(), host.sceneWord(index, 1))
        }
    }

    @Test
    fun preservesKeysWhenIndexIsFull() = runTest {
        val host = recordingHost()
        val shades = 521
        val draws = shades * 3
        val constants = floatArrayOf(0f, -0f, 0f, 1f)
        renderer(host).use { renderer ->
            renderer.begin()
            repeat(draws) { index ->
                constants[2] = (index % shades).toFloat()
                renderer.triangles(0, 1, 1, constants)
            }
            renderer.end()
        }
        repeat(draws) { index ->
            assertEquals(Int.MIN_VALUE, host.sceneWord(index, 1))
            assertEquals((index % shades).toFloat().toRawBits(), host.sceneWord(index, 2))
        }
    }

    private suspend fun renderer(host: RecordingHost) = createRenderer(
        host.canvas, CanvasProgram(FloatArray(4), intArrayOf(-1), host.image, "vertex", "fragment"), ::error, host.platform
    )
}
