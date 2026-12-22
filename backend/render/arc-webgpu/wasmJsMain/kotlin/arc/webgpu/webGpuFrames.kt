@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

/** Frame encoding owns GPU state, but never the CPU-side shader, geometry or image inputs. */
@Suppress("LongMethod") // Native handles and their exact uniform words stay on the JavaScript side.
internal fun webGpuFrames(): JsAny = js("""((device, context, pipeline, points, instances, view, sampler, requireOwner, dispose, usage) => {
    const slots = [], recent = new Array(8);
    const values = new Float32Array(4), words = new Uint32Array(values.buffer);
    let last = null, active = null, index = 0, count = 0, next = 0, layout;
    const matches = slot => slot && slot.x === words[0] && slot.y === words[1] && slot.z === words[2] && slot.w === words[3];
    const allocate = () => {
        if (!layout) layout = pipeline.getBindGroupLayout(0);
        const buffer = device.createBuffer({size:16,usage:usage.UNIFORM | usage.COPY_DST});
        try {
            const group = device.createBindGroup({layout, entries:[
                {binding:0,resource:{buffer}},{binding:1,resource:view},{binding:2,resource:sampler}
            ]});
            return {buffer,group};
        } catch (failure) { buffer.destroy(); throw failure; }
    };
    const bind = pass => {
        if (matches(last)) return;
        let slot;
        for (let i=0; i<count; ++i) if (matches(recent[i])) { slot = recent[i]; break; }
        if (!slot) {
            // Every changed value keeps its own slot until this frame is submitted or discarded.
            if (index === slots.length) slots.push(allocate());
            slot = slots[index++];
            if (!matches(slot)) {
                device.queue.writeBuffer(slot.buffer, 0, values);
                slot.x = words[0]; slot.y = words[1]; slot.z = words[2]; slot.w = words[3];
            }
            recent[next] = slot;
            next = (next + 1) % recent.length;
            if (count < recent.length) ++count;
        }
        pass.setBindGroup(0, slot.group);
        last = slot;
    };
    return {
        begin() {
            requireOwner();
            if (active) throw Error('A WebGPU frame is already open');
            const encoder = device.createCommandEncoder();
            const pass = encoder.beginRenderPass({colorAttachments:[{
                view:context.getCurrentTexture().createView(),
                clearValue:[0.23,0.32,0.24,1],loadOp:'clear',storeOp:'store'
            }]});
            pass.setPipeline(pipeline);
            pass.setVertexBuffer(0, points);
            pass.setVertexBuffer(1, instances);
            index = count = next = 0;
            last = null;
            active = {encoder,pass};
        },
        draw(first, vertices, n, x, y, z, w) {
            if (!active) throw Error('No active WebGPU frame');
            if (vertices === 0 || n === 0) return;
            values[0] = x; values[1] = y; values[2] = z; values[3] = w;
            bind(active.pass);
            active.pass.draw(vertices, n, first);
        },
        end() {
            if (!active) throw Error('No active WebGPU frame');
            const {encoder, pass} = active;
            active = null;
            requireOwner();
            pass.end();
            device.queue.submit([encoder.finish()]);
        },
        close() {
            active = last = null;
            recent.fill(null);
            slots.length = 0;
            dispose();
        }
    };
})""")
