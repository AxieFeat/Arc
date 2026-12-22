@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

/** Tracks the device that most recently configured each browser canvas context. */
internal external interface CanvasBindings : JsAny {

    fun configure(context: JsAny, device: JsAny, format: String)

    fun owns(context: JsAny, device: JsAny): Boolean

    fun release(context: JsAny, device: JsAny)
}

internal fun canvasBindings(): CanvasBindings = js("""{
    const devices = new WeakMap();
    return {
        configure(context, device, format) {
            context.configure({device, format, alphaMode:'opaque'});
            devices.set(context, device);
        },
        owns(context, device) { return devices.get(context) === device; },
        release(context, device) {
            if (devices.get(context) !== device) return;
            devices.delete(context);
            // Do not tear down a configuration installed directly by the host, if the browser can report it.
            if (!context.getConfiguration || context.getConfiguration()?.device === device) context.unconfigure();
        }
    };
}""")
