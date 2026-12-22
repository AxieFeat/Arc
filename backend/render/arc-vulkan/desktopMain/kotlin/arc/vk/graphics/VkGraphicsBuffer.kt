package arc.vk.graphics

import arc.buffer.nioView
import arc.graphics.AbstractGraphicsBuffer
import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import arc.vk.device.VulkanBuffer
import com.ditchoom.buffer.PlatformBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10 as VK
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_INDEX_BUFFER_BIT
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT
import org.lwjgl.vulkan.VkBufferCopy
import org.lwjgl.vulkan.VkBufferMemoryBarrier
import org.lwjgl.vulkan.VkCommandBuffer

internal class VkGraphicsBuffer(
    owner: VkGraphicsDevice,
    description: BufferDescription
) : AbstractGraphicsBuffer(owner, description) {

    private data class Upload(val staging: VulkanBuffer, val offset: Int)

    private val context = owner.context
    private val gpu = context.gpu
    private val copyScope = VulkanBufferScope.of(usage, memoryUsage)
    private val pending = ArrayList<Upload>()
    private var storage = allocate()
    private var lastUse = 0L
    private var readback: VulkanFrame? = null

    override val isReady: Boolean
        get() {
            checkOpen()
            gpu.checkThread()
            return readback?.complete(lastUse, false) ?: true
        }

    private fun allocate(): VulkanBuffer {
        var flags = VK_BUFFER_USAGE_TRANSFER_DST_BIT
        if (BufferUsage.ACCELERATION_STRUCTURE_INPUT in usage) {
            flags = flags or org.lwjgl.vulkan.VK12.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT or
                    org.lwjgl.vulkan.KHRAccelerationStructure.VK_BUFFER_USAGE_ACCELERATION_STRUCTURE_BUILD_INPUT_READ_ONLY_BIT_KHR
        }
        if (BufferUsage.INDIRECT in usage) flags = flags or org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_INDIRECT_BUFFER_BIT
        if (BufferUsage.STORAGE in usage) flags = flags or org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT
        if (BufferUsage.VERTEX in usage) flags = flags or VK_BUFFER_USAGE_VERTEX_BUFFER_BIT
        if (BufferUsage.INDEX in usage) flags = flags or VK_BUFFER_USAGE_INDEX_BUFFER_BIT
        if (BufferUsage.TRANSFER_SOURCE in usage) flags = flags or VK_BUFFER_USAGE_TRANSFER_SRC_BIT
        return VulkanBuffer(gpu, size.toInt(), flags, allowStaging = memoryUsage == MemoryUsage.STATIC)
    }

    override fun upload(data: PlatformBuffer, offset: Int, bytes: Int) {
        gpu.checkThread()
        val view = data.nioView()
        if (lastUse <= gpu.completed && storage.hostVisible && pending.isEmpty()) {
            storage.write(view, bytes, offset)
            return
        }

        // Rename a busy dynamic allocation on full replacement. Partial writes are ordered on the queue.
        if (bytes.toLong() == size && memoryUsage != MemoryUsage.STATIC) {
            val replacement = allocate()
            try {
                replacement.write(view, bytes)
            } catch (failure: Throwable) {
                replacement.cleanup()
                throw failure
            }
            discardPending()
            gpu.defer(storage::cleanup)
            storage = replacement
            lastUse = 0
            return
        }

        val staging = VulkanBuffer(gpu, bytes, VK_BUFFER_USAGE_TRANSFER_SRC_BIT)
        try {
            staging.write(view, bytes)
            if (bytes.toLong() == size) discardPending()
            pending.add(Upload(staging, offset))
        } catch (failure: Throwable) {
            staging.cleanup()
            throw failure
        }
    }

    fun markWritten(offset: Long, bytes: Long) = mark(offset, bytes)

    fun useHandle(): Long {
        checkOpen()
        gpu.checkThread()
        if (pending.isNotEmpty()) {
            val frame = context.transferFrame
            for ((staging, offset) in pending) {
                frame.command.copyFrom(staging.handle, 0, null, offset.toLong(), staging.size.toLong())
                gpu.defer(staging::cleanup)
            }
            pending.clear()
        }
        lastUse = gpu.serial
        return storage.handle
    }

    override fun transfer(destination: AbstractGraphicsBuffer, bytes: Long, sourceOffset: Long, destinationOffset: Long) {
        val frame = context.transferFrame
        val target = destination as VkGraphicsBuffer
        val source = useHandle()
        target.useHandle() // Flush pending target uploads and mark both allocations in use before recording the copy.
        with(target) {
            frame.command.copyFrom(source, sourceOffset, this@VkGraphicsBuffer.copyScope, destinationOffset, bytes)
        }
        if (target.memoryUsage == MemoryUsage.READBACK) target.readback = frame
    }

    override fun download(offset: Int, bytes: Int): ByteArray {
        gpu.checkThread()
        check(checkNotNull(readback).complete(lastUse, true))
        storage.invalidate()
        return ByteArray(bytes).also { storage.mapped.get(offset, it) }
    }

    /** A null source scope denotes newly flushed staging memory, visible to the device on queue submission. */
    private fun VkCommandBuffer.copyFrom(
        source: Long,
        sourceOffset: Long,
        sourceScope: VulkanBufferScope?,
        destinationOffset: Long,
        bytes: Long
    ) {
        val destination = storage.handle
        MemoryStack.stackPush().use { stack ->
            val barriers = VkBufferMemoryBarrier.calloc(if (sourceScope == null) 1 else 2, stack)
            val target = barriers[0].range(destination, destinationOffset, bytes)
            target.srcAccessMask(copyScope.writes).dstAccessMask(VK.VK_ACCESS_TRANSFER_WRITE_BIT)
            if (sourceScope != null) {
                barriers[1]
                    .range(source, sourceOffset, bytes)
                    .srcAccessMask(sourceScope.writes)
                    .dstAccessMask(VK.VK_ACCESS_TRANSFER_READ_BIT)
            }

            // Include readers in the execution scopes so their reads finish before the same bytes are overwritten.
            val transferStages = copyScope.stages or (sourceScope?.stages ?: 0)
            VK.vkCmdPipelineBarrier(this, transferStages, VK.VK_PIPELINE_STAGE_TRANSFER_BIT, 0, null, barriers, null)

            val region = VkBufferCopy.calloc(1, stack).srcOffset(sourceOffset).dstOffset(destinationOffset).size(bytes)
            VK.vkCmdCopyBuffer(this, source, destination, region)

            // Only the destination needs visibility; a later writer of the source needs execution ordering only.
            target.srcAccessMask(VK.VK_ACCESS_TRANSFER_WRITE_BIT).dstAccessMask(copyScope.access)
            barriers.limit(1)
            VK.vkCmdPipelineBarrier(this, VK.VK_PIPELINE_STAGE_TRANSFER_BIT, transferStages, 0, null, barriers, null)
        }
    }

    private fun discardPending() {
        pending.forEach { it.staging.cleanup() }
        pending.clear()
    }

    override fun destroy() {
        gpu.checkThread()
        discardPending()
        gpu.release(this, storage::cleanup)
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
