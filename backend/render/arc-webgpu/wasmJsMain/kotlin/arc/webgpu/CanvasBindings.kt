@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

/** Tracks the configuration installed by the most recent owner of each browser canvas context. */
internal external interface CanvasBindings : JsAny {

    fun configure(context: JsAny, device: JsAny, format: String)

    fun owns(context: JsAny, device: JsAny): Boolean

    fun release(context: JsAny, device: JsAny)
}

internal fun canvasBindings(): CanvasBindings = js("""{
    const owners = new WeakMap();
    const snapshot = config => config && ({
        format:config.format, usage:config.usage, alpha:config.alphaMode, color:config.colorSpace,
        tone:config.toneMapping?.mode, views:Array.from(config.viewFormats || [])
    });
    const current = (context, owner) => {
        // Older implementations cannot report host-side changes. Arc replacements remain detectable.
        if (!context.getConfiguration) return true;
        const config = context.getConfiguration();
        if (!config || config.device !== owner.device) return false;
        const saved = owner.settings;
        if (!saved) return true;
        const views = config.viewFormats, length = views?.length || 0;
        if (config.format !== saved.format || config.usage !== saved.usage || config.alphaMode !== saved.alpha
            || config.colorSpace !== saved.color || config.toneMapping?.mode !== saved.tone || length !== saved.views.length) return false;
        for (let i=0; i<length; ++i) if (views[i] !== saved.views[i]) return false;
        return true;
    };
    return {
        configure(context, device, format) {
            context.configure({device, format, alphaMode:'opaque'});
            const owner = {device, settings:null};
            owners.set(context, owner);
            // Observe the effective, defaulted configuration. The browser may return a fresh object on every query.
            owner.settings = snapshot(context.getConfiguration?.());
        },
        owns(context, device) {
            const owner = owners.get(context);
            return owner?.device === device && current(context, owner);
        },
        release(context, device) {
            const owner = owners.get(context);
            if (owner?.device !== device) return;
            owners.delete(context);
            if (current(context, owner)) context.unconfigure();
        }
    };
}""")
