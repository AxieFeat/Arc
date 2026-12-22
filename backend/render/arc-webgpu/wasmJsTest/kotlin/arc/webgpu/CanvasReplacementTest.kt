@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.CanvasProgram
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

internal class CanvasReplacementTest {

    private fun program(host: RecordingHost) = CanvasProgram(FloatArray(4), intArrayOf(-1), host.image, "vertex", "fragment")

    @Test
    fun closesWithoutLosingNewRenderer() = runTest {
        val host = recordingHost()
        val program = program(host)
        val errors = mutableListOf<String>()
        val report: (String) -> Unit = { errors.add(it) }
        val previous = createRenderer(host.canvas, program, report, host.platform)
        try {
            val current = createRenderer(host.canvas, program, report, host.platform)
            try {
                // CanvasHost.replace(current) closes the previous renderer after construction of the new one.
                host.emitError(0, "old device")
                host.emitError(1, "current device")
                assertEquals(listOf("current device"), errors)
                previous.close()
                assertEquals(1, host.destroyed)
                assertEquals(0, host.unconfigured)
                current.begin()
                current.triangles(0, 1, 1, FloatArray(4))
                current.end()
                assertEquals(1, host.submitted)
            } finally {
                current.close()
            }
        } finally {
            previous.close()
        }
        assertEquals(2, host.destroyed)
        assertEquals(1, host.unconfigured)
    }

    @Test
    fun discardsReconfiguredFrames() = runTest {
        val host = recordingHost()
        val program = program(host)
        val renderer = createRenderer(host.canvas, program, ::error, host.platform)
        try {
            renderer.begin()
            host.replaceFormat()
            assertFails { renderer.end() }
            assertFails { renderer.begin() }
            assertEquals(0, host.submitted)
        } finally {
            renderer.close()
        }
        assertEquals(1, host.destroyed)
        assertEquals(0, host.unconfigured)
    }

    @Test
    fun invalidatesOldDeviceFrames() = runTest {
        val host = recordingHost()
        val program = program(host)
        val renderer = createRenderer(host.canvas, program, ::error, host.platform)
        try {
            renderer.begin()
            host.replaceExternally()
            assertFails { renderer.end() }
            assertFails { renderer.begin() }
            host.emitError(0, "superseded device")
            assertEquals(0, host.submitted)
        } finally {
            renderer.close()
        }
        assertEquals(1, host.destroyed)
        assertEquals(0, host.unconfigured)
    }
}
