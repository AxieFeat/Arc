package arc.texture

import arc.asset.ImageDecoder
import arc.graphics.RgbaImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.lwjgl.stb.STBImage
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer

/**
 * STB decoder shared by asynchronous assets and the immediate desktop texture loader.
 */
object NativeImageDecoder : ImageDecoder {

    override suspend fun decode(bytes: ByteArray): RgbaImage = withContext(Dispatchers.Default) {
        require(bytes.isNotEmpty()) { "Empty image" }
        val encoded = MemoryUtil.memAlloc(bytes.size)
        try {
            decode(encoded.put(bytes).flip()) { width, height, pixels ->
                val rgba = ByteArray(RgbaImage.byteCount(width, height))
                pixels.get(0, rgba)
                RgbaImage(width, height, rgba)
            }
        } finally {
            MemoryUtil.memFree(encoded)
        }
    }

    internal fun <T> decode(encoded: ByteBuffer, consume: (Int, Int, ByteBuffer) -> T): T {
        MemoryStack.stackPush().use { stack ->
            val width = stack.mallocInt(1)
            val height = stack.mallocInt(1)
            val channels = stack.mallocInt(1)
            val pixels = STBImage.stbi_load_from_memory(encoded, width, height, channels, 4)
                ?: error("Image file not loaded: " + STBImage.stbi_failure_reason())

            try {
                // STB frees the address at the current position. Keep the allocation's view unchanged.
                return consume(width[0], height[0], pixels.duplicate().order(pixels.order()))
            } finally {
                STBImage.stbi_image_free(pixels)
            }
        }
    }
}
