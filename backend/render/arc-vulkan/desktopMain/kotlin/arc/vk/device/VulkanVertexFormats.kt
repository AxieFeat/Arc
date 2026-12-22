package arc.vk.device

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_VERTEX_BUFFER_BIT
import org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceFormatProperties
import org.lwjgl.vulkan.VkFormatProperties
import org.lwjgl.vulkan.VkPhysicalDevice

/** Render-thread lookup. Vertex buffer format features are immutable for the selected physical device. */
internal class VulkanVertexFormats(private val query: (Int, MemoryStack) -> Int) {

    private val support = mutableMapOf<Int, Boolean>()

    constructor(device: VkPhysicalDevice) : this({ format, stack ->
        val properties = VkFormatProperties.malloc(stack)
        vkGetPhysicalDeviceFormatProperties(device, format, properties)
        properties.bufferFeatures()
    })

    fun supports(format: Int, stack: MemoryStack): Boolean = support.getOrPut(format) {
        query(format, stack) and VK_FORMAT_FEATURE_VERTEX_BUFFER_BIT != 0
    }
}
