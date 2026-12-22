@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val TYPED_UPLOAD_ARGUMENTS = 9
private const val IMAGE_UPLOAD_ARGUMENTS = 7

internal class CanvasTextureTransferTest {

    @Test
    fun uploadsRgbaSubview() {
        for (foreign in listOf(false, true)) {
            val host = BrowserCanvas()
            val probe = textureUploadProbe(host.canvas, foreign, wide = false)
            try {
                host.unpack.prepare()
                webGL(host.canvas, canvasTestProgram(probe.image)).use {
                    assertEquals(TYPED_UPLOAD_ARGUMENTS, probe.arguments)
                    assertTrue(probe.originalSource)
                    assertTrue(host.unpack.intact)
                    probe.checkPixels()
                    assertEquals(0, host.error())
                }
            } finally {
                probe.close()
                host.close()
            }
        }
    }

    @Test
    fun usesNativeWideGamutImage() {
        checkNativeSource(wide = true, small = false)
    }

    @Test
    fun keepsHostUnpackColorSpace() {
        checkNativeSource(wide = false, small = false, wideTarget = true)
    }

    @Test
    fun keepsSmallImagesOnNativePath() {
        checkNativeSource(wide = false, small = true)
    }

    private fun checkNativeSource(wide: Boolean, small: Boolean, wideTarget: Boolean = false) {
        val host = BrowserCanvas()
        val probe = textureUploadProbe(host.canvas, foreign = false, wide = wide, small = small, wideTarget = wideTarget)
        try {
            host.unpack.prepare()
            webGL(host.canvas, canvasTestProgram(probe.image)).use {
                assertEquals(IMAGE_UPLOAD_ARGUMENTS, probe.arguments)
                assertTrue(probe.originalSource)
                assertTrue(host.unpack.intact)
                probe.checkPixels()
                assertEquals(0, host.error())
            }
        } finally {
            probe.close()
            host.close()
        }
    }
}
