@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.canvasRgba8Pixels

/** Ordinary sRGB ImageData already contains the exact RGBA8 texture bytes; other external sources need browser conversion. */
internal fun webGpuImageUpload(): JsAny = createImageUpload(::canvasRgba8Pixels)

@Suppress("UnusedParameter") // Resolve the current source view at the actual upload, including after asynchronous compute setup.
private fun createImageUpload(pixelsOf: (JsAny) -> JsAny?): JsAny = js("""((device, image, extent, usage) => {
    const pixels = pixelsOf(image), row = extent[0] * 4;
    if (pixels && pixels.byteLength !== row * extent[1]) throw Error('ImageData storage does not match its RGBA8 dimensions');
    const texture = device.createTexture({
        size:extent, format:'rgba8unorm',
        usage:usage.COPY_DST | usage.TEXTURE_BINDING | (pixels ? 0 : usage.RENDER_ATTACHMENT)
    });
    if (pixels) {
        // GPUQueue.writeTexture accepts tight rows; unlike a buffer-to-texture command it does not require 256-byte pitch.
        device.queue.writeTexture({texture}, pixels, {bytesPerRow:row}, extent);
    } else {
        device.queue.copyExternalImageToTexture({source:image}, {texture}, extent);
    }
    return texture;
})""")
