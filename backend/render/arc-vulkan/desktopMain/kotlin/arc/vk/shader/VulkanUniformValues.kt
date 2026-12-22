package arc.vk.shader

import arc.util.pattern.Cleanable
import arc.vk.device.VulkanBuffer
import org.lwjgl.system.MemoryUtil
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkCommandBuffer

/** Canonical named uniforms, plus their immutable dynamic slice for the current submission. */
internal class VulkanUniformValues(private val size: Int) : Cleanable {

    private val data = MemoryUtil.memCalloc(size)
    val words = NamedUniformWords(data)

    private var frame = -1L
    private var offset = 0
    var bufferHandle = VK10.VK_NULL_HANDLE
        private set

    fun push(command: VkCommandBuffer, layout: Long, stages: Int) {
        VK10.vkCmdPushConstants(command, layout, stages, 0, data)
        words.markPublished()
    }

    fun stage(pages: UniformPages<VulkanBuffer>, serial: Long): Int {
        if (serial != frame || words.dirty) {
            val start = pages.reserve(size)
            val page = pages.current
            page.mapped.put(start, data, 0, size)
            bufferHandle = page.handle
            offset = start
            frame = serial
            words.markPublished()
        }
        return offset
    }

    override fun cleanup() {
        MemoryUtil.memFree(data)
    }
}
