@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import arc.graphics.CanvasProgram
import arc.graphics.CanvasRenderer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

/** Runs against a real WebGL2 canvas in the module's browser test target. */
internal class CanvasDrawTest {

    @Test
    fun replacementDrawsItsOwnImageAfterOldRendererCloses() {
        val host = browserCanvas()
        val previous = webGL(host.canvas, program(host.red))
        try {
            val replacement = webGL(host.canvas, program(host.green))
            try {
                assertFails { replacement.triangles(0, 3, 1, white) }
                replacement.begin()
                previous.close()
                replacement.triangles(0, 3, 1, white)
                replacement.end()
                assertTrue(host.pixel(0, 255, 0))
                assertEquals(0, host.error())
            } finally {
                replacement.close()
            }
        } finally {
            previous.close()
            host.close()
        }
    }

    @Test
    fun setupRestoresHostUnpackAndVertexBindings() {
        val host = browserCanvas()
        try {
            host.prepareUpload()
            val renderer = webGL(host.canvas, program(host.red))
            try {
                assertTrue(host.uploadStateIntact())
                frame(renderer)
                assertTrue(host.pixel(255, 0, 0))
                assertEquals(0, host.error())
            } finally {
                renderer.close()
            }
        } finally {
            host.close()
        }
    }

    @Test
    fun setupDoesNotConsumeAnUnrelatedHostError() {
        val host = browserCanvas()
        try {
            host.queueHostError()
            val renderer = webGL(host.canvas, program(host.red))
            try {
                assertTrue(host.receivedHostError())
                frame(renderer)
                assertTrue(host.pixel(255, 0, 0))
                assertEquals(0, host.error())
            } finally {
                renderer.close()
            }
        } finally {
            host.close()
        }
    }

    private fun program(image: JsAny) = CanvasProgram(
        floatArrayOf(-1f, -1f, 0f, 1f, 3f, -1f, 0f, 1f, -1f, 3f, 0f, 1f),
        intArrayOf(-1),
        image,
        "#version 300 es\nlayout(location=0) in vec4 point; void main(){gl_Position=point;}",
        "#version 300 es\nprecision highp float; uniform sampler2D image; uniform vec4 scene;" +
                "out vec4 color; void main(){color=texture(image,vec2(0.5))*scene;}",
    )

    private fun frame(renderer: CanvasRenderer) {
        renderer.begin()
        renderer.triangles(0, 3, 1, white)
        renderer.end()
    }

    private val white = floatArrayOf(1f, 1f, 1f, 1f)
}

private external interface BrowserCanvas : JsAny {

    val canvas: JsAny

    val red: JsAny

    val green: JsAny

    fun prepareUpload()

    fun uploadStateIntact(): Boolean

    fun queueHostError()

    fun receivedHostError(): Boolean

    fun pixel(red: Int, green: Int, blue: Int): Boolean

    fun error(): Int

    fun close()
}

private fun browserCanvas(): BrowserCanvas = js("""{
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = 8;
    const gl = canvas.getContext('webgl2', {alpha:false, antialias:false, depth:false, preserveDrawingBuffer:true});
    if (!gl) throw Error('A WebGL2 browser (a software driver is sufficient) is required for this test');
    const texture = gl.createTexture(), buffer = gl.createBuffer(), vao = gl.createVertexArray(), points = gl.createBuffer();
    const image = (r,g,b) => new ImageData(new Uint8ClampedArray([r,g,b,255]), 1, 1);
    return {
        canvas, red:image(255,0,0), green:image(0,255,0),
        prepareUpload() {
            gl.bindVertexArray(vao); gl.bindBuffer(gl.ARRAY_BUFFER, points);
            gl.activeTexture(gl.TEXTURE3); gl.bindTexture(gl.TEXTURE_2D, texture);
            gl.bindBuffer(gl.PIXEL_UNPACK_BUFFER, buffer);
            gl.pixelStorei(gl.UNPACK_SKIP_PIXELS, 1); gl.pixelStorei(gl.UNPACK_SKIP_ROWS, 1);
            gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true); gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true);
            gl.pixelStorei(gl.UNPACK_COLORSPACE_CONVERSION_WEBGL, gl.NONE);
        },
        uploadStateIntact() {
            return gl.getParameter(gl.VERTEX_ARRAY_BINDING) === vao && gl.getParameter(gl.ARRAY_BUFFER_BINDING) === points
                && gl.getParameter(gl.ACTIVE_TEXTURE) === gl.TEXTURE3 && gl.getParameter(gl.TEXTURE_BINDING_2D) === texture
                && gl.getParameter(gl.PIXEL_UNPACK_BUFFER_BINDING) === buffer && gl.getParameter(gl.UNPACK_SKIP_PIXELS) === 1
                && gl.getParameter(gl.UNPACK_SKIP_ROWS) === 1 && gl.getParameter(gl.UNPACK_FLIP_Y_WEBGL)
                && gl.getParameter(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL) && gl.getParameter(gl.UNPACK_COLORSPACE_CONVERSION_WEBGL) === gl.NONE;
        },
        queueHostError() { gl.enable(0); }, receivedHostError() { return gl.getError() === gl.INVALID_ENUM; },
        pixel(r,g,b) {
            const rgba = new Uint8Array(4);
            gl.readPixels(4,4,1,1,gl.RGBA,gl.UNSIGNED_BYTE,rgba);
            return rgba[0] === r && rgba[1] === g && rgba[2] === b && rgba[3] === 255;
        },
        error() { return gl.getError(); },
        close() {
            gl.deleteVertexArray(vao); gl.deleteBuffer(points); gl.deleteBuffer(buffer); gl.deleteTexture(texture);
            gl.getExtension('WEBGL_lose_context')?.loseContext();
        }
    };
}""")
