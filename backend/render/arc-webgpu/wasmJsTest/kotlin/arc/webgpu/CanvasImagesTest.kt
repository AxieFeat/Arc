@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.CanvasProgram
import kotlinx.coroutines.await
import kotlinx.coroutines.test.runTest
import kotlin.js.Promise
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

internal class CanvasImagesTest {

    @Test
    fun usesIntrinsicMediaSize() = runTest {
        val host = recordingHost()
        for (source in listOf(scaledImage().await(), videoSource(), displayFrame())) {
            createRenderer(host.canvas, program(source), ::error, host.platform).use {
                assertEquals(4, host.imageWidth)
                assertEquals(2, host.imageHeight)
            }
        }
        assertEquals(3, host.destroyed)
    }

    @Test
    fun rejectsMissingImagePixels() = runTest {
        val host = recordingHost()
        assertFails { createRenderer(host.canvas, program(unloadedImage()), ::error, host.platform) }
        assertFails { createRenderer(host.canvas, program(largeImage()), ::error, host.platform) }
        assertEquals(0, host.imageWidth)
        assertEquals(0, host.unconfigured)
        assertEquals(2, host.destroyed)
    }

    private fun program(image: JsAny) = CanvasProgram(FloatArray(4), intArrayOf(-1), image, "vertex", "fragment")
}

private fun scaledImage(): Promise<JsAny> = js("""{
    const source = document.createElement('canvas');
    source.width = 4; source.height = 2;
    const image = new Image(1,1);
    image.src = source.toDataURL();
    return image.decode().then(() => image);
}""")

private fun videoSource(): JsAny = js("({width:8,height:8,videoWidth:4,videoHeight:2})")

private fun displayFrame(): JsAny = js("({codedWidth:16,codedHeight:8,displayWidth:4,displayHeight:2})")

private fun unloadedImage(): JsAny = js("({width:1,height:1,naturalWidth:0,naturalHeight:0})")

private fun largeImage(): JsAny = js("({width:1,height:1,naturalWidth:8193,naturalHeight:2})")
