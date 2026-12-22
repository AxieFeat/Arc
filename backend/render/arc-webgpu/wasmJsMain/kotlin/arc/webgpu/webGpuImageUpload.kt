@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

/** Ordinary sRGB ImageData already contains the exact RGBA8 texture bytes; other external sources need browser conversion. */
internal fun webGpuImageUpload(): JsAny = js("""(() => {
    const prototype = globalThis.ImageData?.prototype;
    const pixelsOf = prototype && Object.getOwnPropertyDescriptor(prototype, 'data')?.get;
    return (device, image, extent, usage) => {
        // The native getter brand-checks both local and foreign-realm ImageData.
        const pixels = pixelsOf && Object.prototype.toString.call(image) === '[object ImageData]' ? pixelsOf.call(image) : null;
        if (pixels && !pixels.byteLength) throw Error('ImageData pixel storage is unavailable');
        const direct = pixels && image.colorSpace === 'srgb' && pixels.BYTES_PER_ELEMENT === 1
            && (image.pixelFormat === undefined || image.pixelFormat === 'rgba-unorm8');
        const row = extent[0] * 4;
        if (direct && pixels.byteLength !== row * extent[1]) throw Error('ImageData storage does not match its RGBA8 dimensions');
        const texture = device.createTexture({
            size:extent, format:'rgba8unorm',
            usage:usage.COPY_DST | usage.TEXTURE_BINDING | (direct ? 0 : usage.RENDER_ATTACHMENT)
        });
        if (direct) {
            // GPUQueue.writeTexture accepts tight rows; unlike a buffer-to-texture command it does not require 256-byte pitch.
            device.queue.writeTexture({texture}, pixels, {bytesPerRow:row}, extent);
        } else {
            device.queue.copyExternalImageToTexture({source:image}, {texture}, extent);
        }
        return texture;
    };
})()""")
