package arc.vk.graphics

import arc.graphics.Attachment
import arc.graphics.ComputeBinding
import arc.graphics.ComputePipeline
import arc.graphics.StorageImage
import arc.buffer.nioView
import arc.graphics.AbstractGraphicsBuffer
import arc.graphics.AbstractGraphicsDevice
import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.GraphicsBuffer
import arc.graphics.MemoryUsage
import arc.graphics.SamplerDescription
import arc.graphics.TextureSampling
import arc.vk.texture.VkTexture
import java.nio.ByteBuffer
import arc.vk.device.VulkanBuffer
import com.ditchoom.buffer.PlatformBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_ACCESS_HOST_READ_BIT
import org.lwjgl.vulkan.VK10.VK_ACCESS_INDEX_READ_BIT
import org.lwjgl.vulkan.VK10.VK_ACCESS_TRANSFER_READ_BIT
import org.lwjgl.vulkan.VK10.VK_ACCESS_TRANSFER_WRITE_BIT
import org.lwjgl.vulkan.VK10.VK_ACCESS_VERTEX_ATTRIBUTE_READ_BIT
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_INDEX_BUFFER_BIT
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_VERTEX_BUFFER_BIT
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_HOST_BIT
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_TRANSFER_BIT
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_VERTEX_INPUT_BIT
import org.lwjgl.vulkan.VK10.vkCmdCopyBuffer
import org.lwjgl.vulkan.VK10.vkCmdPipelineBarrier
import org.lwjgl.vulkan.VkBufferCopy
import org.lwjgl.vulkan.VkMemoryBarrier

internal class VkGraphicsDevice(val context: VkRenderContext) : AbstractGraphicsDevice(context) {

    override fun createGpuTimer(capacity: Int): arc.graphics.GpuTimer {
        checkCurrent()
        check(capabilities.timestamps)
        return VkGpuTimer(capacity)
    }

    override fun createSurfaceProgram(stages: arc.graphics.SurfaceStages, data: arc.graphics.SurfaceData): arc.graphics.SurfaceProgram {
        checkCurrent()
        return VkSurfaceProgram(stages, data)
    }

    override fun checkCurrent() {
        context.gpu.checkThread()
        super.checkCurrent()
    }

    override fun allocateTexture(width: Int, height: Int, rgba: ByteArray) =
        VkTexture(width, height, ByteBuffer.wrap(rgba), repeat = false)

    override fun createSampler(description: SamplerDescription): VkTextureSampler {
        checkCurrent()
        return VkTextureSampler(description.filtering, description.repeat)
    }

    override fun allocateSampler(sampling: TextureSampling) = VkTextureSampler(sampling)

    override fun allocateTarget(description: Attachment) = VkRenderTarget(description)

    override fun createComputePipeline(source: String, bindings: List<ComputeBinding>, words: Int): ComputePipeline {
        checkCurrent()
        require(capabilities.compute && bindings.isNotEmpty())
        require(bindings.none { it.image } || capabilities.storageImages)
        return VkComputePipeline(source, bindings.toList(), words)
    }

    override fun createStorageImage(width: Int, height: Int): StorageImage {
        checkCurrent()
        require(capabilities.storageImages)
        return VkStorageImage(width, height)
    }

    override fun allocate(description: BufferDescription): GraphicsBuffer {
        val gpu = context.gpu
        gpu.checkThread()
        return VkGraphicsBuffer(this, description).also(gpu::track)
    }
}

internal class VkGraphicsBuffer(
    owner: VkGraphicsDevice,
    description: BufferDescription
) : AbstractGraphicsBuffer(owner, description) {

    private data class Upload(val staging: VulkanBuffer, val offset: Int)

    private val context = owner.context
    private val gpu = context.gpu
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
                frame.copy(staging.handle, storage.handle, 0, offset.toLong(), staging.size.toLong())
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
        frame.copy(useHandle(), target.useHandle(), sourceOffset, destinationOffset, bytes)
        if (target.memoryUsage == MemoryUsage.READBACK) target.readback = frame
    }

    private fun VulkanFrame.copy(source: Long, target: Long, from: Long, to: Long, bytes: Long) {
        MemoryStack.stackPush().use { stack ->
            val stages = VK_PIPELINE_STAGE_TRANSFER_BIT or VK_PIPELINE_STAGE_VERTEX_INPUT_BIT
            val access = VK_ACCESS_TRANSFER_WRITE_BIT or VK_ACCESS_TRANSFER_READ_BIT or
                    VK_ACCESS_VERTEX_ATTRIBUTE_READ_BIT or VK_ACCESS_INDEX_READ_BIT
            val barrier = VkMemoryBarrier.calloc(1, stack).`sType$Default`()
                .srcAccessMask(access)
                .dstAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT or VK_ACCESS_TRANSFER_READ_BIT)
            vkCmdPipelineBarrier(command, stages, VK_PIPELINE_STAGE_TRANSFER_BIT, 0, barrier, null, null)

            val region = VkBufferCopy.calloc(1, stack).srcOffset(from).dstOffset(to).size(bytes)
            vkCmdCopyBuffer(command, source, target, region)
            barrier.srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT).dstAccessMask(access or VK_ACCESS_HOST_READ_BIT)
            vkCmdPipelineBarrier(command, VK_PIPELINE_STAGE_TRANSFER_BIT, stages or VK_PIPELINE_STAGE_HOST_BIT, 0, barrier, null, null)
        }
    }

    override fun download(offset: Int, bytes: Int): ByteArray {
        gpu.checkThread()
        check(checkNotNull(readback).complete(lastUse, true))
        storage.invalidate()
        return ByteArray(bytes).also { storage.mapped.get(offset, it) }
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
