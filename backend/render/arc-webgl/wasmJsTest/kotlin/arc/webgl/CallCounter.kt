@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

internal external interface CallCounter : JsAny {

    val canvas: JsAny

    val queries: Int

    val draws: Int

    val uniforms: Int
}

@Suppress("UnusedParameter") // Forward methods to the real context with their original receiver.
internal fun callCounter(canvas: JsAny, gl: JsAny): CallCounter = js("""{
    let queries = 0, draws = 0, uniforms = 0;
    const context = new Proxy(gl, {get(target, name) {
        const value = target[name];
        if (typeof value !== 'function') return value;
        return (...args) => {
            if (name === 'getParameter' || name === 'getIndexedParameter' || name === 'isEnabled') ++queries;
            if (name === 'uniform4f') ++uniforms;
            if (name === 'drawArraysInstanced') ++draws;
            return value.apply(target, args);
        };
    }});
    return {
        canvas:{getContext:() => context, addEventListener:canvas.addEventListener.bind(canvas),
            removeEventListener:canvas.removeEventListener.bind(canvas)},
        get queries() { return queries; }, get draws() { return draws; }, get uniforms() { return uniforms; }
    };
}""")
