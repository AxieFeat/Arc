@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

internal external interface HostFrame : JsAny {

    val intact: Boolean

    val unbound: Boolean

    fun prepare()

    fun close()
}

@Suppress("UnusedParameter") // This host mutates the actual browser WebGL context.
internal fun hostFrame(gl: JsAny): HostFrame = js("""{
    const draw = gl.createFramebuffer(), read = gl.createFramebuffer();
    const texture0 = gl.createTexture(), texture3 = gl.createTexture(), sampler = gl.createSampler();
    const indexed = gl.getExtension('OES_draw_buffers_indexed');
    const caps = [gl.CULL_FACE, gl.DEPTH_TEST, gl.STENCIL_TEST, gl.SCISSOR_TEST, gl.RASTERIZER_DISCARD,
        gl.BLEND, gl.DITHER, gl.SAMPLE_ALPHA_TO_COVERAGE, gl.SAMPLE_COVERAGE];
    let expected;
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
        prepare() {
            gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, null); gl.drawBuffers([gl.NONE]);
            gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, draw); gl.bindFramebuffer(gl.READ_FRAMEBUFFER, read);
            gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D, texture0); gl.bindSampler(0, sampler);
            gl.activeTexture(gl.TEXTURE3); gl.bindTexture(gl.TEXTURE_2D, texture3);
            for (const cap of caps) gl.enable(cap);
            gl.scissor(0,0,1,1); gl.viewport(1,2,3,4); gl.clearColor(0.75,0.5,0.25,1);
            gl.colorMask(false, true, false, false);
            if (indexed) indexed.colorMaskiOES(1, true, false, true, true);
            expected = snapshot();
        },
        get intact() { return snapshot().every((value, index) => value === expected[index]); },
        get unbound() {
            return gl.getParameter(gl.CURRENT_PROGRAM) === null && gl.getParameter(gl.VERTEX_ARRAY_BINDING) === null
                && gl.getParameter(gl.TEXTURE_BINDING_2D) === null;
        },
        close() {
            gl.deleteFramebuffer(draw); gl.deleteFramebuffer(read); gl.deleteSampler(sampler);
            gl.deleteTexture(texture0); gl.deleteTexture(texture3);
        }
    };
}""")
