@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.CanvasProgram
import kotlinx.coroutines.await
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private const val ROW_BYTES = 28
private const val VERTEX_SOURCE = "@vertex fn main(@location(0) point: vec4f) -> @builtin(position) vec4f { return point; }"
private const val FRAGMENT_SOURCE = "@fragment fn main() -> @location(0) vec4f { return vec4f(1,1,1,1); }"

internal class CanvasTextureTransferTest {

    @Test
    fun uploadsOriginalTightRgbaRows() = runTest {
        for (foreign in listOf(false, true)) {
            val probe = imageTransferProbe(foreign, wide = false)
            try {
                webGPU(probe.canvas, program(probe.image), ::error).use {
                    assertEquals(1, probe.writes)
                    assertEquals(0, probe.externalCopies)
                    assertEquals(ROW_BYTES, probe.pitch)
                    assertTrue(probe.originalView)
                    assertFalse(probe.attachment)
                    probe.checkPixels().await()
                }
            } finally {
                probe.close()
            }
        }
    }

    @Test
    fun keepsWideGamutConversion() = runTest {
        val probe = imageTransferProbe(foreign = false, wide = true)
        try {
            webGPU(probe.canvas, program(probe.image), ::error).use {
                assertEquals(0, probe.writes)
                assertEquals(1, probe.externalCopies)
                assertTrue(probe.attachment)
                probe.checkPixels().await()
            }
        } finally {
            probe.close()
        }
    }

    @Test
    fun rejectsMissingImageStorage() = runTest {
        val host = recordingHost()
        val failure = assertFails { createRenderer(host.canvas, program(missingPixels()), ::error, host.platform) }
        assertContains(failure.message.orEmpty(), "ImageData pixel storage")
        assertEquals(0, host.imageWidth)
        assertEquals(0, host.unconfigured)
        assertEquals(1, host.destroyed)
    }

    private fun program(image: JsAny) = CanvasProgram(FloatArray(4), intArrayOf(-1), image, VERTEX_SOURCE, FRAGMENT_SOURCE)
}

private fun missingPixels(): JsAny = js("""{
    const source = new ImageData(2,2);
    structuredClone(source.data.buffer, {transfer:[source.data.buffer]});
    return source;
}""")
