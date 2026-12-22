@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import arc.graphics.BrowserRenderer
import arc.graphics.CanvasCommands
import arc.graphics.CanvasProgram
import arc.graphics.CanvasRenderer
import arc.graphics.toJsFloats

/**
 * Create a WebGL2 canvas renderer. Compute shaders are not supported. Programs and buffers must
 * be recreated after context loss; closing an old renderer does not unbind a replacement.
 *
 * @param canvas Browser canvas that owns the drawing surface.
 * @param program Vertex inputs, RGBA image and GLSL sources to upload.
 *
 * @return Renderer that draws into the canvas between begin and end.
 */
fun webGL(canvas: JsAny, program: CanvasProgram): CanvasRenderer {
    require(program.compute == null) { "WebGL2 does not support compute shaders" }
    val gl = context(canvas)
    val resources = allocateResources(gl, program.vertex, program.fragment, program.vertices.toJsFloats(), program.packedColors(), program.image)
    return try {
        BrowserRenderer("WebGL2", commands(canvas, gl, resources), program)
    } catch (failure: Throwable) {
        resources.close()
        throw failure
    }
}

@Suppress("UnusedParameter") // JavaScript reads canvas from the js expression.
private fun context(canvas: JsAny): JsAny = js("""{
    const gl = canvas.getContext('webgl2', {alpha:false, antialias:false, depth:false});
    if (!gl || gl.isContextLost()) throw Error('WebGL2 unavailable');
    return gl;
}""")

@Suppress("UnusedParameter") // JavaScript reads the parameters from the js expression.
private fun commands(canvas: JsAny, gl: JsAny, resources: WebGlResources): CanvasCommands = js("""{
    let drawing = false, lost = false;
    const onLoss = () => { lost = true; drawing = false; };
    canvas.addEventListener('webglcontextlost', onLoss);
    return {
        begin() {
            if (lost || gl.isContextLost()) { onLoss(); throw Error('WebGL2 context lost; recreate the renderer after restoration'); }
            if (drawing) throw Error('WebGL2 frame already open');
            gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, null);
            gl.useProgram(resources.program);
            gl.bindVertexArray(resources.array);
            gl.activeTexture(gl.TEXTURE0);
            gl.bindTexture(gl.TEXTURE_2D, resources.texture);
            gl.bindSampler(0, null);
            gl.disable(gl.DITHER);
            gl.viewport(0, 0, gl.drawingBufferWidth, gl.drawingBufferHeight);
            gl.clearColor(0.23, 0.32, 0.24, 1);
            gl.clear(gl.COLOR_BUFFER_BIT);
            drawing = true;
        },
        draw(first, count, n, x, y, z, w) {
            if (!drawing) throw Error('No active WebGL2 frame');
            gl.uniform4f(resources.scene, x, y, z, w);
            gl.drawArraysInstanced(gl.TRIANGLES, first, count, n);
        },
        end() {
            if (!drawing) throw Error('No active WebGL2 frame');
            drawing = false;
        },
        close() {
            canvas.removeEventListener('webglcontextlost', onLoss);
            drawing = false;
            if (!lost && !gl.isContextLost()) resources.close();
        }
    };
}""")
