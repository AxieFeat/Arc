@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import arc.graphics.BrowserRenderer
import arc.graphics.CanvasCommands
import arc.graphics.CanvasProgram
import arc.graphics.CanvasRenderer
import arc.graphics.toJsFloats

/**
 * A restored WebGL context needs fresh programs, textures and vertex arrays.
 *
 * @param canvas Browser canvas that owns the drawing surface.
 * @param program Shader program for the canvas renderer.
 *
 * @return Renderer bound to the WebGL canvas.
 */
fun webGL(canvas: JsAny, program: CanvasProgram): CanvasRenderer {
    val commands = create(canvas, program.vertex, program.fragment, program.vertices.toJsFloats(), program.packedColors(), program.image)
    return BrowserRenderer("WebGL2", commands, program)
}

@Suppress("UnusedParameter", "LongMethod", "LongParameterList") // JavaScript reads the parameters by name inside the js expression.
private fun create(
    canvas: JsAny,
    vertex: String,
    fragment: String,
    vertices: JsAny,
    colors: JsAny,
    image: JsAny
): CanvasCommands = js("""{
    const gl = canvas.getContext('webgl2', {alpha:false, antialias:false, depth:false});
    if (!gl || gl.isContextLost()) throw Error('WebGL2 unavailable');
    if (Math.max(image.width, image.height) > gl.getParameter(gl.MAX_TEXTURE_SIZE)) throw Error('Texture exceeds WebGL limits');

    const program = gl.createProgram();
    const texture = gl.createTexture();
    const vao = gl.createVertexArray();
    const points = gl.createBuffer();
    const instances = gl.createBuffer();
    const close = () => {
        gl.useProgram(null);
        gl.bindVertexArray(null);
        gl.deleteVertexArray(vao);
        gl.deleteBuffer(points);
        gl.deleteBuffer(instances);
        gl.deleteTexture(texture);
        gl.deleteProgram(program);
    };
    const attach = (type, text) => {
        const shader = gl.createShader(type);
        try {
            gl.shaderSource(shader, text);
            gl.compileShader(shader);
            if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) throw Error(gl.getShaderInfoLog(shader));
            gl.attachShader(program, shader);
        } finally { gl.deleteShader(shader); }
    };

    try {
        attach(gl.VERTEX_SHADER, vertex);
        attach(gl.FRAGMENT_SHADER, fragment);
        gl.linkProgram(program);
        if (!gl.getProgramParameter(program, gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(program));
        gl.useProgram(program);
        gl.bindVertexArray(vao);
        gl.bindBuffer(gl.ARRAY_BUFFER, points);
        gl.bufferData(gl.ARRAY_BUFFER, vertices, gl.STATIC_DRAW);
        gl.enableVertexAttribArray(0);
        gl.vertexAttribPointer(0, 4, gl.FLOAT, false, 16, 0);
        gl.bindBuffer(gl.ARRAY_BUFFER, instances);
        gl.bufferData(gl.ARRAY_BUFFER, colors, gl.STATIC_DRAW);
        gl.enableVertexAttribArray(1);
        gl.vertexAttribPointer(1, 4, gl.UNSIGNED_BYTE, true, 4, 0);
        gl.vertexAttribDivisor(1, 1);
        gl.disable(gl.DITHER);
        gl.bindTexture(gl.TEXTURE_2D, texture);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST);
        gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
        gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, image);
        gl.uniform1i(gl.getUniformLocation(program, 'image'), 0);
        const scene = gl.getUniformLocation(program, 'scene');
        if (gl.getError() !== gl.NO_ERROR) throw Error('WebGL2 upload failed');
        return {
            begin() {
                gl.viewport(0, 0, gl.drawingBufferWidth, gl.drawingBufferHeight);
                gl.clearColor(0.23, 0.32, 0.24, 1);
                gl.clear(gl.COLOR_BUFFER_BIT);
            },
            draw(first, count, n, x, y, z, w) {
                gl.uniform4f(scene, x, y, z, w);
                gl.drawArraysInstanced(gl.TRIANGLES, first, count, n);
            },
            end() {},
            close
        };
    } catch (failure) {
        close();
        throw failure;
    }
}""")
