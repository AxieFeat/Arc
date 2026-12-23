package arc.texture

import arc.buffer.nioView
import com.ditchoom.buffer.PlatformBuffer
import java.nio.ByteBuffer

/**
 * Decodes RGBA pixels once. The backend must copy them before [upload] returns.
 */
class NativeTextureLoader private constructor(
    override val format: TextureFormat,
    private val upload: (Int, Int, ByteBuffer) -> TextureAtlas
) : TextureAtlasLoader {

    override fun load(buffer: PlatformBuffer, width: Int, height: Int): TextureAtlas {
        val view = buffer.nioView()
        val pixels = if (view.isDirect) view else ByteBuffer.allocateDirect(view.remaining()).put(view).flip()

        if (format == TextureFormat.RAW) {
            require(width > 0 && height > 0 && width.toLong() * height == pixels.remaining().toLong() / 4 && pixels.remaining() % 4 == 0) {
                "Raw RGBA data requires positive dimensions and exactly width * height * 4 bytes"
            }
            return upload(width, height, pixels)
        }

        return NativeImageDecoder.decode(pixels, upload)
    }

    class Factory(upload: (Int, Int, ByteBuffer) -> TextureAtlas) : TextureAtlasLoader.Factory, TextureLoader.Factory {

        private val png = NativeTextureLoader(TextureFormat.PNG, upload)
        private val raw = NativeTextureLoader(TextureFormat.RAW, upload)

        override fun create(format: TextureFormat): TextureAtlasLoader {
            return when (format) {
                TextureFormat.PNG -> png
                TextureFormat.RAW -> raw
            }
        }
    }
}
