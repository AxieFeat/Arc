@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import kotlin.js.Promise

internal external interface CallCounter : JsAny {

    val canvas: JsAny

    val queries: Int

    val draws: Int

    val uniforms: Int

    fun awaitUploadRelease(): Promise<JsAny>
}

@Suppress("UnusedParameter") // Forward methods to the real context with their original receiver.
internal fun callCounter(canvas: JsAny, gl: JsAny): CallCounter = js("""{
    let queries = 0, draws = 0, uniforms = 0;
    const inputs = [];
    const context = new Proxy(gl, {get(target, name) {
        const value = target[name];
        if (typeof value !== 'function') return value;
        return (...args) => {
            if (name === 'getParameter' || name === 'getIndexedParameter' || name === 'isEnabled') ++queries;
            if (name === 'uniform4f') ++uniforms;
            if (name === 'drawArraysInstanced') ++draws;
            if (name === 'bufferData') inputs.push(new WeakRef(args[1]));
            if (name === 'texSubImage2D') inputs.push(new WeakRef(args[args.length - 1]));
            return value.apply(target, args);
        };
    }});
    return {
        canvas:{getContext:() => context, addEventListener:canvas.addEventListener.bind(canvas),
            removeEventListener:canvas.removeEventListener.bind(canvas)},
        get queries() { return queries; }, get draws() { return draws; }, get uniforms() { return uniforms; },
        async awaitUploadRelease() {
            if (inputs.length !== 3) throw Error('Expected two staging buffers and an image at the native upload boundary');
            if (typeof gc !== 'function') throw Error('Use the module headless test launcher with explicit GC');
            gl.finish();
            for (let attempt=0; attempt<8; ++attempt) {
                // WeakRef targets are kept until the end of the job that created or dereferenced them.
                await new Promise(resolve => setTimeout(resolve, 16));
                gc();
                if (inputs.every(input => input.deref() === undefined)) return true;
            }
            throw Error('The active renderer retained its upload inputs');
        }
    };
}""")
