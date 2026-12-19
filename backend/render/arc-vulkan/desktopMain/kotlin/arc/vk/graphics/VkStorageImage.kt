package arc.vk.graphics

import arc.graphics.StorageImage
import arc.texture.EmptyTexture
import arc.vk.device.VulkanImage
import arc.vk.texture.VkSampledTexture
import org.lwjgl.vulkan.VK10 as VK
import org.lwjgl.vulkan.VkCommandBuffer

internal class VkStorageImage(val width: Int, val height: Int) : VkResource(), StorageImage, VkSampledTexture {

    override val repeat = false
    private val image = VulkanImage(device, width, height, VK.VK_IMAGE_USAGE_STORAGE_BIT or VK.VK_IMAGE_USAGE_SAMPLED_BIT)
    var initialized = false

    init {
        device.track(this)
    }

    override fun bind() {
        checkOpen()
        context.texture = this
    }

    override fun unbind() {
        checkOpen()
        context.texture = EmptyTexture
    }

    fun storage(command: VkCommandBuffer): Long {
        checkOpen()
        image.transition(command, VK.VK_IMAGE_LAYOUT_GENERAL)
        return image.view
    }

    override fun prepare(): VulkanImage {
        checkOpen()
        check(initialized) { "Uninitialized storage image" }
        if (!image.sampleable) image.transition(context.transferFrame.command, VK.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
        return image
    }

    override fun destroy() = image.cleanup()
}
