package arc.vk.graphics

import arc.graphics.TextureSampler
import arc.graphics.TextureSampling
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_FILTER_LINEAR
import org.lwjgl.vulkan.VK10.VK_FILTER_NEAREST
import org.lwjgl.vulkan.VK10.VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE
import org.lwjgl.vulkan.VK10.VK_SAMPLER_ADDRESS_MODE_REPEAT
import org.lwjgl.vulkan.VK10.vkCreateSampler
import org.lwjgl.vulkan.VK10.vkDestroySampler
import org.lwjgl.vulkan.VkSamplerCreateInfo

internal class VkTextureSampler(val sampling: TextureSampling, repeat: Boolean = false) : VkResource(), TextureSampler {

    val handle: Long

    init {
        MemoryStack.stackPush().use { stack ->
            val filter = if (sampling == TextureSampling.LINEAR) VK_FILTER_LINEAR else VK_FILTER_NEAREST
            val wrap = if (repeat) VK_SAMPLER_ADDRESS_MODE_REPEAT else VK_SAMPLER_ADDRESS_MODE_CLAMP_TO_EDGE
            val info = VkSamplerCreateInfo.calloc(stack).`sType$Default`()
                .minFilter(filter)
                .magFilter(filter)
                .addressModeU(wrap)
                .addressModeV(wrap)
                .addressModeW(wrap)
                .maxAnisotropy(1f)
            val result = stack.mallocLong(1)
            vkCheck(vkCreateSampler(device.handle, info, null, result), "Create texture sampler")
            handle = result[0]
            device.track(this)
        }
    }

    override fun destroy() {
        vkDestroySampler(device.handle, handle, null)
    }
}
