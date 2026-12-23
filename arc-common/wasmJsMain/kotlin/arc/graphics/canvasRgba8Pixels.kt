@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.graphics

import arc.annotations.InternalApi

private val pixelsGetter: JsAny? =
    js("""globalThis.ImageData && Object.getOwnPropertyDescriptor(globalThis.ImageData.prototype, 'data')?.get || null""")

/**
 * Return the original straight-alpha RGBA8 view of sRGB ImageData, or null if the browser must convert this source.
 * The native getter brand-checks both local and foreign-realm ImageData. Missing pixel storage is rejected.
 *
 * @param image Native image supplied for upload.
 * @return Borrowed typed-array view; do not retain or mutate it.
 */
@InternalApi
fun canvasRgba8Pixels(image: JsAny): JsAny? = nativePixels(image, pixelsGetter)

@Suppress("UnusedParameter") // Leave browser media, floating-point pixels and color conversion on the native image path.
private fun nativePixels(image: JsAny, pixelsOf: JsAny?): JsAny? = js("""{
    if (!pixelsOf || Object.prototype.toString.call(image) !== '[object ImageData]') return null;
    const pixels = pixelsOf.call(image);
    if (!pixels.byteLength) throw Error('ImageData pixel storage is unavailable');
    return image.colorSpace === 'srgb' && pixels.BYTES_PER_ELEMENT === 1
        && (image.pixelFormat === undefined || image.pixelFormat === 'rgba-unorm8') ? pixels : null;
}""")
