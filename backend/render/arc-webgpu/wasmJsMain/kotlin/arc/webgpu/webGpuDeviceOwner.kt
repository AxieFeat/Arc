@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

// Keep escaping listeners and frame callbacks outside shader/image/typed-array upload scope.
// A GPUDevice or GPUQueue can remain reachable after the renderer is closed.
internal fun webGpuDeviceOwner(): JsAny = js("""((device, request, bindings, lost) => {
    let context = null, active = true;
    const frame = {current:null, lost:false};
    const requireDevice = () => { if (frame.lost) throw Error('WebGPU device lost; recreate the renderer'); };
    const report = message => {
        if (active && (!context || bindings.owns(context, device))) lost(message);
    };
    const onError = event => { if (!frame.lost) report(event.error.message); };
    const close = () => {
        if (!active) return;
        active = false;
        frame.current = null;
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
        device.lost.then(info => {
            // A canvas can still return this device from getConfiguration() after it has already been lost.
            frame.lost = true;
            frame.current = null;
            report(info.message || 'WebGPU device lost');
        });
    } catch (failure) { close(); throw failure; }
    return {
        frame, requireDevice,
        configure(canvas, format) {
            requireDevice();
            context = canvas.getContext('webgpu');
            if (!context) throw Error('WebGPU canvas unavailable');
            bindings.configure(context, device, format);
            return context;
        },
        requireOwner() {
            requireDevice();
            if (!active || !bindings.owns(context, device)) throw Error('WebGPU canvas has been replaced');
        },
        close
    };
})""")
