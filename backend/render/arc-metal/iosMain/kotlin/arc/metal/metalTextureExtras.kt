@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
package arc.metal

import arc.graphics.RgbaImage
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Metal.MTLPixelFormatRGBA8Unorm
import platform.Metal.MTLRegionMake2D
import platform.Metal.MTLTextureDescriptor
import platform.Metal.MTLTextureProtocol
import platform.Metal.MTLTextureUsageShaderRead

import platform.Metal.MTLDeviceProtocol

@Suppress("MagicNumber") // RGBA8 stores four bytes per texel.
internal fun MTLDeviceProtocol.uploadTexture(image: RgbaImage): MTLTextureProtocol {
    val descriptor = MTLTextureDescriptor.texture2DDescriptorWithPixelFormat(
        MTLPixelFormatRGBA8Unorm, image.width.toULong(), image.height.toULong(), false
    )
    descriptor.usage = MTLTextureUsageShaderRead
    val texture = checkNotNull(newTextureWithDescriptor(descriptor))
    val region = MTLRegionMake2D(0u, 0u, image.width.toULong(), image.height.toULong())
    image.pixels.usePinned { texture.replaceRegion(region, 0u, it.addressOf(0), image.width.toULong() * 4u) }
    return texture
}
