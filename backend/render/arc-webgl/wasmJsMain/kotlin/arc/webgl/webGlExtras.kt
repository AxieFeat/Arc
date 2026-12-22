@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import arc.graphics.BrowserRenderer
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
fun webGL(canvas: JsAny, program: CanvasProgram): CanvasRenderer =
    webGL(canvas, program, WebGlStateMode.DEDICATED)

/**
 * Draw to a dedicated or shared WebGL2 context. The frame scope owns presentation until end.
 * Context loss drops pending draws before the browser delivers its event; after restoration,
 * construct a new renderer. The host decides whether to prevent the context-loss event's default.
 *
 * @param canvas Browser canvas that owns the drawing surface.
 * @param program Vertex inputs, RGBA image and GLSL sources to upload.
 * @param mode Whether to return native drawing state to the host after each frame.
 *
 * @return Renderer for this generation of the WebGL2 context.
 */
fun webGL(canvas: JsAny, program: CanvasProgram, mode: WebGlStateMode): CanvasRenderer {
    require(program.compute == null) { "WebGL2 does not support compute shaders" }
    val gl = context(canvas)
    val resources = allocateResources(gl, program.vertex, program.fragment, program.vertices.toJsFloats(), program.packedColors(), program.image)
    return try {
        BrowserRenderer("WebGL2", frameCommands(canvas, gl, resources, mode == WebGlStateMode.SHARED, frameOwners), program)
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

private val frameOwners: JsAny = js("new WeakMap()")
