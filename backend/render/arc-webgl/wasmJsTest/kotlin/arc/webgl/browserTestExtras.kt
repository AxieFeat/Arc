@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import kotlin.js.Promise

internal external interface BrowserCanvas : JsAny {

    val canvas: JsAny

    val countedCanvas: JsAny

    val queries: Int

    val draws: Int

    val uniforms: Int

    val red: JsAny

    val green: JsAny

    fun loseAndRestore(): Promise<JsAny>

    fun prepareHostFrame()

    fun frameStateIntact(): Boolean

    fun drawObjectsUnbound(): Boolean

    fun prepareUpload()

    fun uploadStateIntact(): Boolean

    fun queueHostError()

    fun receivedHostError(): Boolean

    fun pixel(red: Int, green: Int, blue: Int): Boolean

    fun error(): Int

    fun close()
}

internal fun browserCanvas(): BrowserCanvas = js("""{
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = 8;
    const gl = canvas.getContext('webgl2', {alpha:false, antialias:false, depth:false, preserveDrawingBuffer:true});
    if (!gl) throw Error('A WebGL2 browser (a software driver is sufficient) is required for this test');
    const texture = gl.createTexture(), buffer = gl.createBuffer(), vao = gl.createVertexArray(), points = gl.createBuffer();
    const image = (r,g,b) => new ImageData(new Uint8ClampedArray([r,g,b,255]), 1, 1);
    const draw = gl.createFramebuffer(), read = gl.createFramebuffer(), texture0 = gl.createTexture(), sampler = gl.createSampler();
    const indexed = gl.getExtension('OES_draw_buffers_indexed');
    const caps = [gl.CULL_FACE, gl.DEPTH_TEST, gl.STENCIL_TEST, gl.SCISSOR_TEST, gl.RASTERIZER_DISCARD,
        gl.BLEND, gl.DITHER, gl.SAMPLE_ALPHA_TO_COVERAGE, gl.SAMPLE_COVERAGE];
    let expected, hadLoss = false, queries = 0, draws = 0, uniforms = 0;
    const counters = new Proxy(gl, {get(target, name) {
        const value = target[name];
        if (typeof value !== 'function') return value;
        return (...args) => {
            if (name === 'getParameter' || name === 'getIndexedParameter' || name === 'isEnabled') ++queries;
            if (name === 'uniform4f') ++uniforms;
            if (name === 'drawArraysInstanced') ++draws;
            return value.apply(target, args);
        };
    }});
    const snapshot = () => {
        const active = gl.getParameter(gl.ACTIVE_TEXTURE), fbo = gl.getParameter(gl.DRAW_FRAMEBUFFER_BINDING);
        const binding = gl.getParameter(gl.TEXTURE_BINDING_2D);
        gl.activeTexture(gl.TEXTURE0); gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, null);
        const output = gl.getParameter(gl.DRAW_BUFFER0), zero = gl.getParameter(gl.TEXTURE_BINDING_2D), filter = gl.getParameter(gl.SAMPLER_BINDING);
        gl.activeTexture(active); gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, fbo);
        return [active, fbo, binding, output, zero, filter, gl.getParameter(gl.READ_FRAMEBUFFER_BINDING), gl.getParameter(gl.CURRENT_PROGRAM),
            gl.getParameter(gl.VERTEX_ARRAY_BINDING), gl.getParameter(gl.VIEWPORT).join(), gl.getParameter(gl.COLOR_CLEAR_VALUE).join(),
            gl.getParameter(gl.COLOR_WRITEMASK).join(), gl.getParameter(gl.SCISSOR_BOX).join(), ...caps.map(cap => gl.isEnabled(cap)),
            indexed ? gl.getIndexedParameter(gl.COLOR_WRITEMASK, 1).join() : 'unindexed'];
    };
    return {
        canvas, countedCanvas:{getContext:() => counters, addEventListener:canvas.addEventListener.bind(canvas),
            removeEventListener:canvas.removeEventListener.bind(canvas)},
        get queries() { return queries; }, get draws() { return draws; }, get uniforms() { return uniforms; },
        red:image(255,0,0), green:image(0,255,0),
        loseAndRestore() {
            hadLoss = true;
            const extension = gl.getExtension('WEBGL_lose_context');
            return new Promise((resolve, reject) => {
                if (!extension) { reject(Error('WEBGL_lose_context is unavailable')); return; }
                canvas.addEventListener('webglcontextrestored', () => resolve(true), {once:true});
                canvas.addEventListener('webglcontextlost', event => {
                    event.preventDefault();
                    setTimeout(() => extension.restoreContext(), 0);
                }, {once:true});
                extension.loseContext();
            });
        },
        prepareHostFrame() {
            gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, null); gl.drawBuffers([gl.NONE]);
            gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, draw); gl.bindFramebuffer(gl.READ_FRAMEBUFFER, read);
            gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, texture0); gl.bindSampler(0, sampler);
            gl.activeTexture(gl.TEXTURE3); gl.bindTexture(gl.TEXTURE_2D, texture);
            for (const cap of caps) gl.enable(cap);
            gl.scissor(0,0,1,1); gl.viewport(1,2,3,4); gl.clearColor(0.75,0.5,0.25,1);
            gl.colorMask(false, true, false, false);
            if (indexed) indexed.colorMaskiOES(1, true, false, true, true);
            expected = snapshot();
        },
        frameStateIntact() { return snapshot().every((value, index) => value === expected[index]); },
        drawObjectsUnbound() {
            return gl.getParameter(gl.CURRENT_PROGRAM) === null && gl.getParameter(gl.VERTEX_ARRAY_BINDING) === null
                && gl.getParameter(gl.TEXTURE_BINDING_2D) === null;
        },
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
            const previous = gl.getParameter(gl.READ_FRAMEBUFFER_BINDING);
            gl.bindFramebuffer(gl.READ_FRAMEBUFFER, null);
            gl.readPixels(4,4,1,1,gl.RGBA,gl.UNSIGNED_BYTE,rgba);
            gl.bindFramebuffer(gl.READ_FRAMEBUFFER, previous);
            return rgba[0] === r && rgba[1] === g && rgba[2] === b && rgba[3] === 255;
        },
        error() { return gl.getError(); },
        close() {
            if (!hadLoss) {
                gl.deleteVertexArray(vao); gl.deleteBuffer(points); gl.deleteBuffer(buffer); gl.deleteTexture(texture);
                gl.deleteFramebuffer(draw); gl.deleteFramebuffer(read); gl.deleteSampler(sampler); gl.deleteTexture(texture0);
            }
            gl.getExtension('WEBGL_lose_context')?.loseContext();
        }
    };
}""")
