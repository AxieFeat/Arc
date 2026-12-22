@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import kotlin.js.Promise

internal external interface LossProbe : JsAny {

    val occurred: Boolean

    fun restore(): Promise<JsAny>
}

@Suppress("UnusedParameter") // Request an actual browser loss, event and restoration.
internal fun lossProbe(canvas: JsAny, gl: JsAny): LossProbe = js("""{
    let occurred = false;
    return {
        get occurred() { return occurred; },
        restore() {
            const extension = gl.getExtension('WEBGL_lose_context');
            return new Promise((resolve, reject) => {
                if (!extension) { reject(Error('WEBGL_lose_context is unavailable')); return; }
                canvas.addEventListener('webglcontextrestored', () => resolve(true), {once:true});
                canvas.addEventListener('webglcontextlost', event => {
                    event.preventDefault();
                    setTimeout(() => extension.restoreContext(), 0);
                }, {once:true});
                occurred = true;
                extension.loseContext();
            });
        }
    };
}""")
