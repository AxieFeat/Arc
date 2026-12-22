@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

// A command buffer may still reference every scene recorded before submission. Dynamic offsets
// keep those 16-byte values distinct while sharing a buffer and bind group across many draws.
internal fun webGpuScenePages(): JsAny = js("""({
    layout(device, stages) {
        const visibility = stages.VERTEX | stages.FRAGMENT;
        return device.createBindGroupLayout({entries:[
            {binding:0, visibility, buffer:{type:'uniform', hasDynamicOffset:true, minBindingSize:16}},
            {binding:1, visibility, texture:{sampleType:'float', viewDimension:'2d'}},
            {binding:2, visibility, sampler:{type:'filtering'}}
        ]});
    },
    storage(device, layout, view, sampler, usage) {
        const stride = Math.max(16, device.limits.minUniformBufferOffsetAlignment);
        const limit = Math.min(64, 1 + Math.floor((device.limits.maxBufferSize - 16) / stride));
        let page = null, slots = 0;
        return {
            allocate() {
                if (!page || page.used === page.capacity) {
                    const capacity = Math.max(1, Math.min(limit, slots));
                    // The first two scenes each need only sixteen bytes; subsequent pages grow up to the cap.
                    const buffer = device.createBuffer({size:(capacity - 1) * stride + 16, usage:usage.UNIFORM | usage.COPY_DST});
                    try {
                        const group = device.createBindGroup({layout, entries:[
                            {binding:0, resource:{buffer, size:16}}, {binding:1, resource:view}, {binding:2, resource:sampler}
                        ]});
                        page = {buffer, group, capacity, used:0};
                        slots += capacity;
                    } catch (failure) { buffer.destroy(); throw failure; }
                }
                return {buffer:page.buffer, group:page.group, offset:page.used++ * stride};
            },
            clear() { page = null; slots = 0; }
        };
    }
})""")
