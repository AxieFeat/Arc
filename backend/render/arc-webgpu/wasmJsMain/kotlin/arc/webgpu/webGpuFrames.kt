@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

/** Frame encoding owns GPU state, but never the CPU-side shader, geometry or image inputs. */
internal fun webGpuFrames(): JsAny = createFrames(webGpuSceneLookup())

@Suppress("UnusedParameter", "LongMethod") // Native frames own the lookup for their exact uniform words.
private fun createFrames(lookup: JsAny): JsAny = js("""((device, context, pipeline, points, instances, owner, pages) => {
    const cache = lookup();
    const slots = [], offset = new Uint32Array(1);
    const values = new Float32Array(4), words = new Uint32Array(values.buffer);
    const frame = owner.frame;
    let last = null, index = 0;
    const inactive = () => { owner.requireDevice(); throw Error('No active WebGPU frame'); };
    const matches = slot => slot && slot.x === words[0] && slot.y === words[1] && slot.z === words[2] && slot.w === words[3];
    const bind = pass => {
        if (matches(last)) return;
        let slot = cache.find(words[0], words[1], words[2], words[3]);
        if (!slot) {
            // Every changed value keeps its own slot until this frame is submitted or discarded.
            if (index === slots.length) slots.push(pages.allocate());
            slot = slots[index];
            if (!matches(slot)) {
                device.queue.writeBuffer(slot.buffer, slot.offset, values);
                slot.x = words[0]; slot.y = words[1]; slot.z = words[2]; slot.w = words[3];
            }
            ++index;
            cache.remember(slot);
        }
        offset[0] = slot.offset;
        pass.setBindGroup(0, slot.group, offset, 0, 1);
        last = slot;
    };
    return {
        begin() {
            owner.requireOwner();
            if (frame.current) throw Error('A WebGPU frame is already open');
            const encoder = device.createCommandEncoder();
            const pass = encoder.beginRenderPass({colorAttachments:[{
                view:context.getCurrentTexture().createView(),
                clearValue:[0.23,0.32,0.24,1],loadOp:'clear',storeOp:'store'
            }]});
            pass.setPipeline(pipeline);
            pass.setVertexBuffer(0, points);
            pass.setVertexBuffer(1, instances);
            index = 0;
            cache.reset();
            last = null;
            frame.current = {encoder,pass};
        },
        draw(first, vertices, n, x, y, z, w) {
            const active = frame.current;
            if (!active) inactive();
            if (vertices === 0 || n === 0) return;
            values[0] = x; values[1] = y; values[2] = z; values[3] = w;
            bind(active.pass);
            active.pass.draw(vertices, n, first);
        },
        end() {
            const active = frame.current;
            if (!active) inactive();
            const {encoder, pass} = active;
            frame.current = null;
            owner.requireOwner();
            pass.end();
            device.queue.submit([encoder.finish()]);
        },
        close() {
            frame.current = last = null;
            cache.clear();
            slots.length = 0;
            pages.clear();
            owner.close();
        }
    };
})""")
