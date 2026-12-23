@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

internal class BrowserCanvas : AutoCloseable {

    val canvas: JsAny = createCanvas()
    private val gl = createContext(canvas)
    val red = testImage(red = 255, green = 0)
    val green = testImage(red = 0, green = 255)
    val frame = hostFrame(gl)
    val unpack = hostUnpack(gl)
    val calls = callCounter(canvas, gl)
    val loss = lossProbe(canvas, gl)

    fun pixel(red: Int, green: Int, blue: Int) = readPixel(gl, red, green, blue)

    fun error(): Int = nativeError(gl)

    fun queueHostError() = queueError(gl)

    fun receivedHostError(): Boolean = consumedError(gl)

    override fun close() {
        if (!loss.occurred) {
            frame.close()
            unpack.close()
        }
        releaseContext(gl)
    }
}

private fun createCanvas(): JsAny = js("""{
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = 8;
    return canvas;
}""")

@Suppress("UnusedParameter") // Arguments are read by WebGL in the js expression.
private fun createContext(canvas: JsAny): JsAny = js("""{
    const gl = canvas.getContext('webgl2', {alpha:false, antialias:false, depth:false, preserveDrawingBuffer:true});
    if (!gl) throw Error('A WebGL2 browser (a software driver is sufficient) is required for this test');
    return gl;
}""")

@Suppress("UnusedParameter") // Arguments are read by WebGL in the js expression.
internal fun testImage(red: Int, green: Int): JsAny = js("new ImageData(new Uint8ClampedArray([red,green,0,255]), 1, 1)")

@Suppress("UnusedParameter") // Arguments are read by WebGL in the js expression.
private fun readPixel(gl: JsAny, red: Int, green: Int, blue: Int): Boolean = js("""{
    const rgba = new Uint8Array(4), previous = gl.getParameter(gl.READ_FRAMEBUFFER_BINDING);
    gl.bindFramebuffer(gl.READ_FRAMEBUFFER, null);
    gl.readPixels(4,4,1,1,gl.RGBA,gl.UNSIGNED_BYTE,rgba);
    gl.bindFramebuffer(gl.READ_FRAMEBUFFER, previous);
    return rgba[0] === red && rgba[1] === green && rgba[2] === blue && rgba[3] === 255;
}""")

@Suppress("UnusedParameter") // Arguments are read by WebGL in the js expression.
private fun nativeError(gl: JsAny): Int = js("gl.getError()")

@Suppress("UnusedParameter") // Arguments are read by WebGL in the js expression.
private fun queueError(gl: JsAny): Unit = js("{ gl.enable(0); }")

@Suppress("UnusedParameter") // Arguments are read by WebGL in the js expression.
private fun consumedError(gl: JsAny): Boolean = js("gl.getError() === gl.INVALID_ENUM")

@Suppress("UnusedParameter") // Arguments are read by WebGL in the js expression.
private fun releaseContext(gl: JsAny): Unit = js("{ gl.getExtension('WEBGL_lose_context')?.loseContext(); }")
