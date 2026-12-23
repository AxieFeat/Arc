package arc.asset

import arc.graphics.RgbaImage

/**
 * Decodes encoded image data into owned RGBA8 pixels without accessing a graphics device.
 */
fun interface ImageDecoder {

    /**
     * Returns pixels in top-to-bottom row order. Input bytes remain owned by the caller.
     *
     * @param bytes Encoded image data.
     *
     * @return Decoded pixels in RGBA order.
     */
    suspend fun decode(bytes: ByteArray): RgbaImage
}
