package arc.vk.texture

import arc.texture.Texture
import arc.vk.device.VulkanImage

internal interface VkSampledTexture : Texture {

    val repeat: Boolean
    val depth: Boolean get() = false
    fun checkReadable() = Unit
    fun prepare(): VulkanImage
}
