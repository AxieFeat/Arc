@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import kotlin.js.Promise

internal external interface RecordingHost : JsAny {

    val platform: JsAny

    val canvas: JsAny

    val image: JsAny

    val imageWidth: Int

    val imageHeight: Int

    val listening: Int

    val destroyed: Int

    val unconfigured: Int

    val submitted: Int

    val buffers: Int

    val discardedBuffers: Int

    val groups: Int

    val writes: Int

    val binds: Int

    val draws: Int

    fun limitStreams(bufferBytes: Int, storageBytes: Int, workgroups: Int)

    fun failNextGroup()

    fun awaitUploadRelease(): Promise<JsAny>

    fun sceneWord(index: Int, word: Int): Int

    fun emitError(index: Int, message: String)

    fun replaceFormat()

    fun replaceExternally()
}

internal fun recordingHost(): RecordingHost = createHost(recordingIo(), recordingLimits())

@Suppress("UnusedParameter") // JavaScript owns the recording device.
private fun createHost(io: JsAny, streamLimits: JsAny): RecordingHost = js("""{
    let active, configuration, destroyed = 0, unconfigured = 0, submitted = 0;
    let buffers = 0, groups = 0, writes = 0, binds = 0, draws = 0, discarded = 0, failGroup = false;
    const scenes = [], uploads = [], imageSize = [0,0];
    const context = {
        configure(options) { active = options.device; configuration = options; },
        getConfiguration() { return active ? {...configuration} : null; },
        unconfigure() { active = null; ++unconfigured; },
        getCurrentTexture() {
            if (!active) throw Error('Canvas is not configured');
            return {createView:() => active};
        }
    };
    const {limits, limitStreams} = streamLimits;
    const listeners = [];
    const noop = () => {};
    const make = () => ({});
    const device = () => {
        const owner = {
            lost:new Promise(noop), destroy() { ++destroyed; },
            queue:io.queue(() => ++writes, () => ++submitted, scenes, uploads, imageSize),
            addEventListener(name, callback) { if (name === 'uncapturederror') listeners.push(callback); },
            removeEventListener(name, callback) { const i = listeners.indexOf(callback); if (i >= 0) listeners[i] = null; },
            pushErrorScope:noop, popErrorScope:async () => null,
            limits,
            createBuffer({size, usage}) {
                if (!(usage & 4)) return {};
                ++buffers;
                return {uniform:true, bytes:new ArrayBuffer(size), destroy() { ++discarded; }};
            },
            createSampler:make, createShaderModule:make, createBindGroupLayout:make, createPipelineLayout:make,
            createBindGroup({entries}) {
                if (failGroup) { failGroup = false; throw Error('Cannot create bind group'); }
                ++groups; return entries[0].resource;
            },
            createTexture:({size}) => ({size,createView:make}),
            createRenderPipelineAsync:async () => ({getBindGroupLayout:make}),
            createCommandEncoder:() => io.encoder(owner, () => ++binds, () => ++draws)
        };
        return owner;
    };
    const gpu = io.gpu(device);
    return {
        canvas:{getContext:() => context}, image:{width:1,height:1},
        platform:{gpu, stages:{VERTEX:1,FRAGMENT:2}, buffers:{COPY_DST:1,VERTEX:2,UNIFORM:4}, textures:{COPY_DST:1,TEXTURE_BINDING:2,RENDER_ATTACHMENT:4}},
        limitStreams,
        get imageWidth() { return imageSize[0]; }, get imageHeight() { return imageSize[1]; },
        get listening() { return listeners.filter(Boolean).length; },
        awaitUploadRelease:() => io.released(uploads),
        failNextGroup() { failGroup = true; }, get discardedBuffers() { return discarded; },
        get buffers() { return buffers; }, get groups() { return groups; }, get writes() { return writes; },
        get binds() { return binds; }, get draws() { return draws; }, sceneWord(index, word) { return scenes[index][word]; },
        emitError(index, message) { listeners[index]?.({error:{message}}); },
        replaceExternally() { context.configure({device:{}}); },
        replaceFormat() { context.configure({...configuration, format:'bgra8unorm'}); },
        get destroyed() { return destroyed; }, get unconfigured() { return unconfigured; }, get submitted() { return submitted; }
    };
}""")

private fun recordingLimits(): JsAny = js("""{
    const limits = {
        minUniformBufferOffsetAlignment:256, maxUniformBufferBindingSize:65536, maxBufferSize:268435456,
        maxTextureDimension2D:8192, maxStorageBufferBindingSize:134217728, maxComputeWorkgroupsPerDimension:65535
    };
    return {limits, limitStreams(bufferBytes, storageBytes, workgroups) {
        limits.maxBufferSize = bufferBytes; limits.maxStorageBufferBindingSize = storageBytes; limits.maxComputeWorkgroupsPerDimension = workgroups;
    }};
}""")

private fun recordingIo(): JsAny = js("""({
    gpu:device => ({requestAdapter:async () => ({requestDevice:async () => device()}), getPreferredCanvasFormat:() => 'rgba8unorm'}),
    async released(uploads) {
        if (uploads.length !== 3) throw Error('Expected geometry, instance colors and an external image');
        if (typeof gc !== 'function') throw Error('Use the explicit-GC headless test launcher');
        for (let i=0; i<8; ++i) {
            await new Promise(resolve => setTimeout(resolve, 16));
            gc();
            if (uploads.every(ref => ref.deref() === undefined)) return true;
        }
        throw Error('WebGPU retained an uploaded CPU input');
    },
    queue(written, submitted, scenes, uploads, imageSize) {
        return {
            writeBuffer(buffer, offset, typed) {
                if (!buffer.uniform) { uploads.push(new WeakRef(typed)); return; }
                written();
                new Uint8Array(buffer.bytes, offset, typed.byteLength).set(new Uint8Array(typed.buffer, typed.byteOffset, typed.byteLength));
            },
            copyExternalImageToTexture({source}, {texture}, size) {
                if (size[0] !== texture.size[0] || size[1] !== texture.size[1]) throw Error('Size differs between allocation and upload');
                [imageSize[0], imageSize[1]] = size;
                uploads.push(new WeakRef(source));
            },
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
                    setBindGroup(slot, group, offsets, first, count) {
                        const offset = offsets[first];
                        if (count !== 1 || offset % 256 || offset + 16 > group.buffer.bytes.byteLength) throw Error('Invalid dynamic uniform offset');
                        bound(); binding = {buffer:group.buffer, offset};
                    },
                    draw() { drawn(); recorded.push(binding); }, end() {}
                };
            },
            finish:() => recorded
        };
    }
})""")
