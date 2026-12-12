package arc.texture

import kotlin.jvm.JvmStatic

import arc.annotations.ImmutableType
import arc.asset.AssetLike
import com.ditchoom.buffer.PlatformBuffer

/**
 * Represents a texture in the rendering system.
 */
@ImmutableType
interface Texture : TextureLike {

    companion object {

        /**
         * Create [Texture] from [AssetLike] object.
         *
         * @param asset Asset for Texture in png format.
         *
         * @return New instance of [Texture].
         */
        @JvmStatic
        fun png(asset: AssetLike): Texture = TextureLoader.PNG.load(asset)

        /**
         * Create [Texture] from a byte array.
         *
         * @param bytes Bytes of texture in png format.
         *
         * @return New instance of [Texture].
         */
        @JvmStatic
        fun png(bytes: ByteArray): Texture = TextureLoader.PNG.load(bytes)

        /**
         * Create [Texture] from byte buffer.
         *
         * @param buffer Byte buffer of texture in png format.
         *
         * @return New instance of [Texture].
         */
        @JvmStatic
        fun png(buffer: PlatformBuffer): Texture = TextureLoader.PNG.load(buffer)

        /**
         * Create [Texture] from [AssetLike] object.
         *
         * @param asset Asset for Texture in RGBA8 format.
         * @param width Texture width in pixels.
         * @param height Texture height in pixels.
         *
         * @return New instance of [Texture].
         */
        @JvmStatic
        fun raw(asset: AssetLike, width: Int, height: Int): Texture = TextureLoader.RAW.load(asset, width, height)

        /**
         * Create [Texture] from a byte array.
         *
         * @param bytes Bytes of texture in RGBA8 format.
         * @param width Texture width in pixels.
         * @param height Texture height in pixels.
         *
         * @return New instance of [Texture].
         */
        @JvmStatic
        fun raw(bytes: ByteArray, width: Int, height: Int): Texture = TextureLoader.RAW.load(bytes, width, height)

        /**
         * Create [Texture] from byte buffer.
         *
         * @param buffer Byte buffer of texture in RGBA8 format.
         * @param width Texture width in pixels.
         * @param height Texture height in pixels.
         *
         * @return New instance of [Texture].
         */
        @JvmStatic
        fun raw(buffer: PlatformBuffer, width: Int, height: Int): Texture = TextureLoader.RAW.load(buffer, width, height)
    }
}
