@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import arc.graphics.CanvasCommands

internal fun frameCommands(canvas: JsAny, gl: JsAny, resources: WebGlResources, shared: Boolean, owners: JsAny): CanvasCommands =
    createCommands(canvas, gl, resources, shared, owners, frameState(gl, shared))

@Suppress("UnusedParameter", "LongMethod", "LongParameterList") // JS owns this renderer's frame lease.
private fun createCommands(
    canvas: JsAny,
    gl: JsAny,
    resources: WebGlResources,
    shared: Boolean,
    owners: JsAny,
    state: WebGlFrameState,
): CanvasCommands = js("""{
    let drawing = false, lost = false, saved = null;
    const token = { retire(other) {
        // An older dedicated renderer can own bindings captured at the start of this shared frame.
        // If it closes now, restore null rather than rebinding any of its deleted objects.
        if (!saved) return;
        if (saved.program === other.program) saved.program = null;
        if (saved.array === other.array) saved.array = null;
        if (saved.texture === other.texture) saved.texture = null;
    }};
    const release = () => {
        if (owners.get(gl) === token) owners.delete(gl);
        saved = null;
        drawing = false;
    };
    const onLoss = () => {
        // Old objects are invalid even after the browser restores this same context object.
        lost = true;
        saved = null;
        if (owners.get(gl) === token) owners.delete(gl);
    };
    const finish = () => {
        try {
            if (saved && !lost && !gl.isContextLost()) state.restore(saved);
        } finally { release(); }
    };
    canvas.addEventListener('webglcontextlost', onLoss);
    return {
        begin() {
            if (drawing || owners.has(gl)) throw Error('A WebGL2 frame is already open on this canvas');
            if (gl.isContextLost()) {
                // A scheduled frame may precede the contextlost event. Dropping it lets the host's session recover.
                onLoss();
                drawing = true;
                return;
            }
            if (lost) throw Error('WebGL2 context was restored; recreate the renderer');
            if (shared) saved = state.capture();
            drawing = true;
            owners.set(gl, token);
            try { state.apply(resources); }
            catch (failure) { finish(); throw failure; }
        },
        draw(first, count, n, x, y, z, w) {
            if (!drawing) throw Error('No active WebGL2 frame');
            if (lost || count === 0 || n === 0) return;
            if (resources.scene !== null) gl.uniform4f(resources.scene, x, y, z, w);
            gl.drawArraysInstanced(gl.TRIANGLES, first, count, n);
        },
        end() {
            if (!drawing) throw Error('No active WebGL2 frame');
            finish();
        },
        close() {
            canvas.removeEventListener('webglcontextlost', onLoss);
            try { if (drawing) finish(); }
            finally {
                if (!lost && !gl.isContextLost()) {
                    owners.get(gl)?.retire(resources);
                    resources.close();
                }
            }
        }
    };
}""")
