package arc.vk.util

import arc.vk.VulkanUnavailableException
import org.lwjgl.vulkan.VK10

internal object VkUtils {

    // LWJGL exposes uint32_t limits as signed integers. Arc indexes buffers and bindings with Int.
    fun Int.asLimit(): Int = if (this < 0) Int.MAX_VALUE else this

    @JvmStatic
    fun vkCheck(err: Int, errMsg: String) {
        if (err != VK10.VK_SUCCESS) {
            val reason = when (err) {
                VK10.VK_ERROR_OUT_OF_HOST_MEMORY -> "VK_ERROR_OUT_OF_HOST_MEMORY"
                VK10.VK_ERROR_OUT_OF_DEVICE_MEMORY -> "VK_ERROR_OUT_OF_DEVICE_MEMORY"
                VK10.VK_ERROR_DEVICE_LOST -> "VK_ERROR_DEVICE_LOST"
                VK10.VK_ERROR_LAYER_NOT_PRESENT -> "VK_ERROR_LAYER_NOT_PRESENT"
                VK10.VK_ERROR_EXTENSION_NOT_PRESENT -> "VK_ERROR_EXTENSION_NOT_PRESENT"
                VK10.VK_ERROR_INCOMPATIBLE_DRIVER -> throw VulkanUnavailableException("$errMsg: VK_ERROR_INCOMPATIBLE_DRIVER")
                else -> "VkResult $err"
            }
            throw RuntimeException("$errMsg: $reason")
        }
    }
}
