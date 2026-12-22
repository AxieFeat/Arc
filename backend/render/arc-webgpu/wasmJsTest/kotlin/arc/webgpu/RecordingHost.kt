@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

internal external interface RecordingHost : JsAny {

    val platform: JsAny

    val canvas: JsAny

    val image: JsAny

    val destroyed: Int

    val unconfigured: Int

    val submitted: Int

    val buffers: Int

    val groups: Int

    val writes: Int

    val binds: Int

    val draws: Int

    fun sceneWord(index: Int, word: Int): Int

    fun emitError(index: Int, message: String)

    fun replaceExternally()
}

internal fun recordingHost(): RecordingHost = createHost(recordingIo())

@Suppress("UnusedParameter") // JavaScript owns the recording device.
private fun createHost(io: JsAny): RecordingHost = js("""{
    let active, destroyed = 0, unconfigured = 0, submitted = 0;
    let buffers = 0, groups = 0, writes = 0, binds = 0, draws = 0;
    const scenes = [];
    const context = {
        configure(options) { active = options.device; },
        getConfiguration() { return active ? {device:active} : null; },
        unconfigure() { active = null; ++unconfigured; },
        getCurrentTexture() {
            if (!active) throw Error('Canvas is not configured');
            return {createView:() => active};
        }
    };
    const listeners = [];
    const noop = () => {};
    const make = () => ({});
    const device = () => {
        const owner = {
            lost:new Promise(noop), destroy() { ++destroyed; },
            queue:io.queue(() => ++writes, () => ++submitted, scenes),
            addEventListener(name, callback) { if (name === 'uncapturederror') listeners.push(callback); },
            pushErrorScope:noop, popErrorScope:async () => null,
            limits:{minUniformBufferOffsetAlignment:256},
            createBuffer({size, usage}) {
                if (!(usage & 4)) return {};
                ++buffers;
                return {uniform:true, bytes:new ArrayBuffer(size)};
            },
            createSampler:make, createShaderModule:make,
            createBindGroup({entries}) { ++groups; return entries[0].resource; },
            createTexture:() => ({createView:make}),
            createRenderPipelineAsync:async () => ({getBindGroupLayout:make}),
            createCommandEncoder:() => io.encoder(owner, () => ++binds, () => ++draws)
        };
        return owner;
    };
    const gpu = {
        requestAdapter:async () => ({requestDevice:async () => device()}),
        getPreferredCanvasFormat:() => 'rgba8unorm'
    };
    return {
        canvas:{getContext:() => context}, image:{width:1,height:1},
        platform:{gpu, buffers:{COPY_DST:1,VERTEX:2,UNIFORM:4}, textures:{COPY_DST:1,TEXTURE_BINDING:2,RENDER_ATTACHMENT:4}},
        get buffers() { return buffers; }, get groups() { return groups; }, get writes() { return writes; },
        get binds() { return binds; }, get draws() { return draws; }, sceneWord(index, word) { return scenes[index][word]; },
        emitError(index, message) { listeners[index]({error:{message}}); },
        replaceExternally() { context.configure({device:{}}); },
        get destroyed() { return destroyed; }, get unconfigured() { return unconfigured; }, get submitted() { return submitted; }
    };
}""")

private fun recordingIo(): JsAny = js("""({
    queue(written, submitted, scenes) {
        return {
            writeBuffer(buffer, offset, typed) {
                if (!buffer.uniform) return;
                written();
                new Uint8Array(buffer.bytes, offset, typed.byteLength).set(new Uint8Array(typed.buffer, typed.byteOffset, typed.byteLength));
            },
            copyExternalImageToTexture() {},
            submit(lists) {
                submitted();
                for (const list of lists) for (const binding of list) {
                    scenes.push(Array.from(new Int32Array(binding.buffer.bytes, binding.offset || 0, 4)));
                }
            }
        };
    },
    encoder(owner, bound, drawn) {
        const recorded = [];
        let binding;
        return {
            beginRenderPass(options) {
                if (options.colorAttachments[0].view !== owner) throw Error('Wrong device for this canvas');
                return {
                    setPipeline() {}, setVertexBuffer() {},
                    setBindGroup(slot, group) { bound(); binding = group; },
                    draw() { drawn(); recorded.push(binding); }, end() {}
                };
            },
            finish:() => recorded
        };
    }
})""")
