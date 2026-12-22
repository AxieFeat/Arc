@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import kotlin.js.Promise

/** Observe the actual native upload and read the fully populated texture through a test-only copy-source usage. */
internal external interface ImageTransferProbe : JsAny {

    val canvas: JsAny

    val image: JsAny

    val writes: Int

    val externalCopies: Int

    val pitch: Int

    val originalView: Boolean

    val attachment: Boolean

    fun checkPixels(): Promise<JsAny>

    fun close()
}

internal fun imageTransferProbe(foreign: Boolean, wide: Boolean): ImageTransferProbe = createTransferProbe(foreign, wide, textureReadback())

@Suppress("UnusedParameter") // Install the narrowly scoped spies for one renderer; close restores the original native methods.
private fun createTransferProbe(foreign: Boolean, wide: Boolean, read: JsAny): ImageTransferProbe = js("""{
    const width = 7, height = 3, size = 4*width*height, extent = [width,height];
    const frame = foreign ? document.body.appendChild(document.createElement('iframe')) : null;
    const realm = frame ? frame.contentWindow : globalThis;
    const data = new realm.Uint8ClampedArray(new realm.ArrayBuffer(size + 32), 12, size);
    for (let i=0; i<width*height; ++i) {
        data[i*4]=(37*i+63)&255; data[i*4+1]=(183-17*i)&255; data[i*4+2]=(113*i+27)&255; data[i*4+3]=[0,1,7,30,128,255,255][i%width];
    }
    const image = new realm.ImageData(data, width, height, {colorSpace:wide ? 'display-p3' : 'srgb'}), expected = data.slice();
    const deviceProto = GPUDevice.prototype, queueProto = GPUQueue.prototype;
    const make = deviceProto.createTexture, write = queueProto.writeTexture, copy = queueProto.copyExternalImageToTexture;
    let device, target, writes = 0, copies = 0, pitch = 0, matches = false, attachment = false;
    deviceProto.createTexture = function(desc) {
        if (desc.format !== 'rgba8unorm' || !(desc.usage & GPUTextureUsage.TEXTURE_BINDING)) return make.call(this,desc);
        device = this; attachment = !!(desc.usage & GPUTextureUsage.RENDER_ATTACHMENT);
        return target = make.call(this,{...desc, usage:desc.usage | GPUTextureUsage.COPY_SRC});
    };
    queueProto.writeTexture = function(destination, values, layout, area) {
        if (destination.texture === target) { ++writes; pitch = layout.bytesPerRow; matches = values === image.data && values.byteOffset === 12; }
        return write.call(this,destination,values,layout,area);
    };
    queueProto.copyExternalImageToTexture = function(source,destination,area) {
        if (destination.texture === target) ++copies;
        return copy.call(this,source,destination,area);
    };
    return {
        canvas:document.createElement('canvas'), image,
        get writes() {return writes;}, get externalCopies() {return copies;}, get pitch() {return pitch;},
        get originalView() {return matches;}, get attachment() {return attachment;},
        async checkPixels() {
            if (!wide) {
                image.data.fill(0); // GPU bytes must survive overwriting the caller's view after upload.
                return read(device,target,extent,expected,null);
            }
            const usage = GPUTextureUsage;
            const reference = make.call(device,{size:extent,format:'rgba8unorm',usage:usage.COPY_SRC | usage.COPY_DST | usage.RENDER_ATTACHMENT});
            try {
                copy.call(device.queue,{source:image},{texture:reference},extent);
                return await read(device,target,extent,null,reference);
            } finally {reference.destroy();}
        },
        close() {deviceProto.createTexture=make; queueProto.writeTexture=write; queueProto.copyExternalImageToTexture=copy; frame?.remove();}
    };
}""")

private fun textureReadback(): JsAny = js("""(async (device,target,extent,expected,reference) => {
    const [width,height] = extent, row = Math.ceil(width*4/256)*256, bytes = row*height;
    const staging = device.createBuffer({size:bytes*(reference ? 2 : 1),usage:GPUBufferUsage.COPY_DST | GPUBufferUsage.MAP_READ});
    try {
        const commands = device.createCommandEncoder();
        commands.copyTextureToBuffer({texture:target},{buffer:staging,bytesPerRow:row},extent);
        if (reference) commands.copyTextureToBuffer({texture:reference},{buffer:staging,offset:bytes,bytesPerRow:row},extent);
        device.queue.submit([commands.finish()]);
        await staging.mapAsync(GPUMapMode.READ);
        const actual = new Uint8Array(staging.getMappedRange());
        for (let y=0; y<height; ++y) for (let x=0; x<width*4; ++x) {
            const value = reference ? actual[bytes+y*row+x] : expected[y*width*4+x];
            if (actual[y*row+x] !== value) throw Error('Texture byte mismatch at row ' + y + ', byte ' + x);
        }
        return true;
    } finally {staging.destroy();}
})""")
