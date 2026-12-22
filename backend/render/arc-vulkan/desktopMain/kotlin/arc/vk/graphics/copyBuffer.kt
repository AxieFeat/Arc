package arc.vk.graphics

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10 as VK
import org.lwjgl.vulkan.VkBufferCopy
import org.lwjgl.vulkan.VkBufferMemoryBarrier
import org.lwjgl.vulkan.VkCommandBuffer

/** A null source scope denotes newly flushed staging memory, visible to the device on queue submission. */
internal fun VkCommandBuffer.copyBuffer(
    source: Long,
    sourceOffset: Long,
    sourceScope: VulkanBufferScope?,
    destination: Long,
    destinationOffset: Long,
    destinationScope: VulkanBufferScope,
    bytes: Long
) {
    MemoryStack.stackPush().use { stack ->
        val barriers = VkBufferMemoryBarrier.calloc(if (sourceScope == null) 1 else 2, stack)
        val target = barriers[0].range(destination, destinationOffset, bytes)
        target.srcAccessMask(destinationScope.writes).dstAccessMask(VK.VK_ACCESS_TRANSFER_WRITE_BIT)
        if (sourceScope != null) {
            barriers[1].range(source, sourceOffset, bytes)
                .srcAccessMask(sourceScope.writes).dstAccessMask(VK.VK_ACCESS_TRANSFER_READ_BIT)
        }

        // Include readers in the execution scopes so their reads finish before the same bytes are overwritten.
        val stages = destinationScope.stages or (sourceScope?.stages ?: 0)
        VK.vkCmdPipelineBarrier(this, stages, VK.VK_PIPELINE_STAGE_TRANSFER_BIT, 0, null, barriers, null)

        val region = VkBufferCopy.calloc(1, stack).srcOffset(sourceOffset).dstOffset(destinationOffset).size(bytes)
        VK.vkCmdCopyBuffer(this, source, destination, region)

        // Only the destination needs visibility; a later writer of the source needs execution ordering only.
        target.srcAccessMask(VK.VK_ACCESS_TRANSFER_WRITE_BIT).dstAccessMask(destinationScope.access)
        barriers.limit(1)
        VK.vkCmdPipelineBarrier(this, VK.VK_PIPELINE_STAGE_TRANSFER_BIT, stages, 0, null, barriers, null)
    }
}

private fun VkBufferMemoryBarrier.range(buffer: Long, offset: Long, bytes: Long): VkBufferMemoryBarrier {
    return `sType$Default`()
        .srcQueueFamilyIndex(VK.VK_QUEUE_FAMILY_IGNORED)
        .dstQueueFamilyIndex(VK.VK_QUEUE_FAMILY_IGNORED)
        .buffer(buffer)
        .offset(offset)
        .size(bytes)
}
