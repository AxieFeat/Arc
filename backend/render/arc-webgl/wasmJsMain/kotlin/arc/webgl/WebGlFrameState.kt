@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

/**
 * Captures only state that a canvas frame changes. Framebuffer draw selection belongs to the
 * default framebuffer; the texture and sampler belong to unit zero, not the previously active unit.
 */
internal external interface WebGlFrameState : JsAny {

    fun capture(): JsAny

    fun apply(resources: WebGlResources)

    fun restore(saved: JsAny)
}

@Suppress("UnusedParameter", "LongMethod") // JavaScript drives native WebGL state.
internal fun frameState(gl: JsAny, shared: Boolean): WebGlFrameState = js("""{
    const caps = [gl.CULL_FACE, gl.DEPTH_TEST, gl.STENCIL_TEST, gl.SCISSOR_TEST, gl.RASTERIZER_DISCARD,
        gl.DITHER, gl.SAMPLE_ALPHA_TO_COVERAGE, gl.SAMPLE_COVERAGE];
    const back = [gl.BACK], none = [gl.NONE];
    const indexed = shared ? gl.getExtension('OES_draw_buffers_indexed') : null;
    const blend = enabled => {
        if (indexed) {
            if (enabled) indexed.enableiOES(gl.BLEND, 0); else indexed.disableiOES(gl.BLEND, 0);
        } else if (enabled) gl.enable(gl.BLEND); else gl.disable(gl.BLEND);
    };
    const mask = (r,g,b,a) => {
        if (indexed) indexed.colorMaskiOES(0,r,g,b,a); else gl.colorMask(r,g,b,a);
    };
    return {
        capture() {
            if (gl.getParameter(gl.TRANSFORM_FEEDBACK_ACTIVE) && !gl.getParameter(gl.TRANSFORM_FEEDBACK_PAUSED)) {
                throw Error('Pause transform feedback before a shared WebGL2 frame');
            }
            const saved = {
                draw:gl.getParameter(gl.DRAW_FRAMEBUFFER_BINDING), active:gl.getParameter(gl.ACTIVE_TEXTURE),
                program:gl.getParameter(gl.CURRENT_PROGRAM), array:gl.getParameter(gl.VERTEX_ARRAY_BINDING),
                view:gl.getParameter(gl.VIEWPORT), clear:gl.getParameter(gl.COLOR_CLEAR_VALUE),
                mask:gl.getParameter(gl.COLOR_WRITEMASK), blend:gl.isEnabled(gl.BLEND), enabled:caps.map(cap => gl.isEnabled(cap))
            };
            try {
                if (saved.draw) gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, null);
                saved.output = gl.getParameter(gl.DRAW_BUFFER0);
                if (saved.active !== gl.TEXTURE0) gl.activeTexture(gl.TEXTURE0);
                saved.texture = gl.getParameter(gl.TEXTURE_BINDING_2D);
                saved.sampler = gl.getParameter(gl.SAMPLER_BINDING);
            } finally {
                if (saved.active !== gl.TEXTURE0) gl.activeTexture(saved.active);
                if (saved.draw) gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, saved.draw);
            }
            return saved;
        },
        apply(resources) {
            gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, null);
            gl.drawBuffers(back);
            gl.useProgram(resources.program);
            gl.bindVertexArray(resources.array);
            gl.activeTexture(gl.TEXTURE0);
            gl.bindTexture(gl.TEXTURE_2D, resources.texture);
            gl.bindSampler(0, null);
            for (const cap of caps) gl.disable(cap);
            blend(false);
            mask(true, true, true, true);
            gl.viewport(0, 0, gl.drawingBufferWidth, gl.drawingBufferHeight);
            gl.clearColor(0.23, 0.32, 0.24, 1);
            gl.clear(gl.COLOR_BUFFER_BIT);
        },
        restore(saved) {
            gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, null);
            gl.drawBuffers(saved.output === gl.NONE ? none : back);
            if (saved.draw) gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER, saved.draw);
            gl.useProgram(saved.program);
            gl.bindVertexArray(saved.array);
            gl.activeTexture(gl.TEXTURE0);
            gl.bindTexture(gl.TEXTURE_2D, saved.texture);
            gl.bindSampler(0, saved.sampler);
            if (saved.active !== gl.TEXTURE0) gl.activeTexture(saved.active);
            for (let i=0; i<caps.length; ++i) {
                if (saved.enabled[i]) gl.enable(caps[i]); else gl.disable(caps[i]);
            }
            blend(saved.blend);
            mask(...saved.mask);
            gl.viewport(...saved.view);
            gl.clearColor(...saved.clear);
        }
    };
}""")
