@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

internal external interface HostUnpack : JsAny {

    val intact: Boolean

    fun prepare()

    fun close()
}

@Suppress("UnusedParameter") // This host mutates the actual browser WebGL context.
internal fun hostUnpack(gl: JsAny): HostUnpack = js("""{
    const texture = gl.createTexture(), buffer = gl.createBuffer(), vao = gl.createVertexArray(), points = gl.createBuffer();
    return {
        prepare() {
            gl.bindVertexArray(vao); gl.bindBuffer(gl.ARRAY_BUFFER, points);
            gl.activeTexture(gl.TEXTURE3); gl.bindTexture(gl.TEXTURE_2D, texture);
            gl.bindBuffer(gl.PIXEL_UNPACK_BUFFER, buffer);
            gl.pixelStorei(gl.UNPACK_ROW_LENGTH, 11); gl.pixelStorei(gl.UNPACK_ALIGNMENT, 8);
            gl.pixelStorei(gl.UNPACK_SKIP_PIXELS, 1); gl.pixelStorei(gl.UNPACK_SKIP_ROWS, 1);
            gl.pixelStorei(gl.UNPACK_FLIP_Y_WEBGL, true); gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true);
            gl.pixelStorei(gl.UNPACK_COLORSPACE_CONVERSION_WEBGL, gl.NONE);
        },
        get intact() {
            return gl.getParameter(gl.VERTEX_ARRAY_BINDING) === vao && gl.getParameter(gl.ARRAY_BUFFER_BINDING) === points
                && gl.getParameter(gl.ACTIVE_TEXTURE) === gl.TEXTURE3 && gl.getParameter(gl.TEXTURE_BINDING_2D) === texture
                && gl.getParameter(gl.UNPACK_ROW_LENGTH) === 11 && gl.getParameter(gl.UNPACK_ALIGNMENT) === 8
                && gl.getParameter(gl.PIXEL_UNPACK_BUFFER_BINDING) === buffer && gl.getParameter(gl.UNPACK_SKIP_PIXELS) === 1
                && gl.getParameter(gl.UNPACK_SKIP_ROWS) === 1 && gl.getParameter(gl.UNPACK_FLIP_Y_WEBGL)
                && gl.getParameter(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL) && gl.getParameter(gl.UNPACK_COLORSPACE_CONVERSION_WEBGL) === gl.NONE;
        },
        close() { gl.deleteVertexArray(vao); gl.deleteBuffer(points); gl.deleteBuffer(buffer); gl.deleteTexture(texture); }
    };
}""")
