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
    // Older implementations cannot report host-side reconfiguration; the registry still tracks Arc replacements.
    const current = (context, device) => !context.getConfiguration || context.getConfiguration()?.device === device;
    return {
        configure(context, device, format) {
            context.configure({device, format, alphaMode:'opaque'});
            devices.set(context, device);
        },
        owns(context, device) { return devices.get(context) === device && current(context, device); },
        release(context, device) {
            if (devices.get(context) !== device) return;
            devices.delete(context);
            if (current(context, device)) context.unconfigure();
        }
    };
}""")
