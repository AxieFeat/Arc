package arc.vk.graphics

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkCommandBuffer

/** The compute bind point of the primary frame command buffer; graphics bindings are independent. */
internal class VulkanComputeState {

    private var pipeline = VK10.VK_NULL_HANDLE
    private var descriptorLayout = VK10.VK_NULL_HANDLE
    private var descriptorSet = VK10.VK_NULL_HANDLE

    fun bind(stack: MemoryStack, command: VkCommandBuffer, next: Long, layout: Long, set: Long) {
        if (next != pipeline) {
            VK10.vkCmdBindPipeline(command, VK10.VK_PIPELINE_BIND_POINT_COMPUTE, next)
            pipeline = next
        }
        if (set != descriptorSet || layout != descriptorLayout) {
            VK10.vkCmdBindDescriptorSets(command, VK10.VK_PIPELINE_BIND_POINT_COMPUTE, layout, 0, stack.longs(set), null)
            descriptorLayout = layout
            descriptorSet = set
        }
    }

    fun reset() {
        pipeline = VK10.VK_NULL_HANDLE
        descriptorLayout = VK10.VK_NULL_HANDLE
        descriptorSet = VK10.VK_NULL_HANDLE
    }
}
