package arc.vk.texture

import arc.texture.NativeTextureLoader
import arc.texture.Texture
import arc.texture.TextureAtlas
import arc.vk.device.VulkanBuffer
import arc.vk.device.VulkanImage
import arc.vk.graphics.VkResource
import java.nio.ByteBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_SAMPLED_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_TRANSFER_DST_BIT
import org.lwjgl.vulkan.VK10.vkCmdCopyBufferToImage

internal interface VkSampledTexture : Texture {

    val repeat: Boolean
    val depth: Boolean get() = false
    fun checkReadable() = Unit
    fun prepare(): VulkanImage
}

internal class VkTexture(
    override val width: Int,
    override val height: Int,
    pixels: ByteBuffer,
    override val repeat: Boolean
) : VkResource(), VkSampledTexture, TextureAtlas {

    private val image: VulkanImage
    val allocatedBytes get() = image.allocatedBytes
    private var upload: VulkanBuffer?

    init {
        require(width > 0 && height > 0 && Math.multiplyExact(Math.multiplyExact(width, height), 4) == pixels.remaining()) {
            "RGBA texture needs positive dimensions and exactly width * height * 4 bytes"
        }

        image = VulkanImage(device, width, height, VK_IMAGE_USAGE_TRANSFER_DST_BIT or VK_IMAGE_USAGE_SAMPLED_BIT)
        upload = null
        try {
            val staging = VulkanBuffer(device, pixels.remaining(), VK_BUFFER_USAGE_TRANSFER_SRC_BIT)
            upload = staging
            staging.write(pixels)
            device.track(this)
        } catch (failure: Throwable) {
            destroy()
            throw failure
        }
    }

    override fun prepare(): VulkanImage {
        checkOpen()
        val staging = upload ?: return image
        context.endPass()
        val command = context.frame.command

        MemoryStack.stackPush().use { stack ->
            image.transition(command, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL)
            vkCmdCopyBufferToImage(command, staging.handle, image.handle, VK_IMAGE_LAYOUT_TRANSFER_DST_OPTIMAL, image.copyRegion(stack))
            image.transition(command, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
        }

        device.defer(staging::cleanup)
        upload = null
        return image
    }

    override fun bind() {
        checkOpen()
        context.texture = this
    }

    override fun unbind() {
        checkOpen()
        context.texture = arc.texture.EmptyTexture
    }

    override fun destroy() {
        upload?.cleanup()
        image.cleanup()
    }

    companion object {

        val factory = NativeTextureLoader.Factory { width, height, pixels ->
            VkTexture(width, height, pixels, repeat = true)
        }
    }
}
