@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

// Keep escaping listeners and frame callbacks outside shader/image/typed-array upload scope.
// A GPUDevice or GPUQueue can remain reachable after the renderer is closed.
internal fun webGpuDeviceOwner(): JsAny = js("""((device, request, bindings, lost) => {
    let context = null, active = true;
    const report = message => {
        if (active && (!context || bindings.owns(context, device))) lost(message);
    };
    const onError = event => report(event.error.message);
    const close = () => {
        if (!active) return;
        active = false;
        try {
            request.signal.removeEventListener('abort', close);
            device.removeEventListener('uncapturederror', onError);
            if (context) bindings.release(context, device);
        } finally {
            context = null;
            device.destroy();
        }
    };
    try {
        request.signal.addEventListener('abort', close, {once:true});
        device.addEventListener('uncapturederror', onError);
        device.lost.then(info => report(info.message || 'WebGPU device lost'));
    } catch (failure) { close(); throw failure; }
    return {
        configure(canvas, format) {
            context = canvas.getContext('webgpu');
            if (!context) throw Error('WebGPU canvas unavailable');
            bindings.configure(context, device, format);
            return context;
        },
        requireOwner() {
            if (!active || !bindings.owns(context, device)) throw Error('WebGPU canvas has been replaced');
        },
        close
    };
})""")
