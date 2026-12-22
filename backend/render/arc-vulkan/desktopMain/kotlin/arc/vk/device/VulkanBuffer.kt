package arc.vk.device

import arc.util.pattern.Cleanable
import arc.vk.util.VkUtils.vkCheck
import java.nio.ByteBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.util.vma.Vma.VMA_ALLOCATION_CREATE_HOST_ACCESS_ALLOW_TRANSFER_INSTEAD_BIT
import org.lwjgl.util.vma.Vma.VMA_ALLOCATION_CREATE_HOST_ACCESS_RANDOM_BIT
import org.lwjgl.util.vma.Vma.VMA_ALLOCATION_CREATE_HOST_ACCESS_SEQUENTIAL_WRITE_BIT
import org.lwjgl.util.vma.Vma.VMA_ALLOCATION_CREATE_MAPPED_BIT
import org.lwjgl.util.vma.Vma.VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE
import org.lwjgl.util.vma.Vma.VMA_MEMORY_USAGE_AUTO_PREFER_HOST
import org.lwjgl.util.vma.Vma.vmaCreateBuffer
import org.lwjgl.util.vma.Vma.vmaDestroyBuffer
import org.lwjgl.util.vma.Vma.vmaFlushAllocations
import org.lwjgl.util.vma.Vma.vmaGetAllocationMemoryProperties
import org.lwjgl.util.vma.Vma.vmaInvalidateAllocations
import org.lwjgl.util.vma.VmaAllocationCreateInfo
import org.lwjgl.util.vma.VmaAllocationInfo
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT
import org.lwjgl.vulkan.VK10.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT
import org.lwjgl.vulkan.VK10.VK_SHARING_MODE_EXCLUSIVE
import org.lwjgl.vulkan.VkBufferCreateInfo

/**
 * Persistently mapped storage. VMA prefers device-local memory for vertex and uniform data
 * when the device exposes a host-visible heap.
 */
internal class VulkanBuffer(
    private val device: VulkanDevice,
    val size: Int,
    usage: Int,
    allowStaging: Boolean = false,
    deviceOnly: Boolean = false
) : Cleanable {

    val handle: Long
    val allocatedBytes: Long
    private val mapping: ByteBuffer?
    val mapped get() = checkNotNull(mapping)
    val hostVisible get() = mapping != null
    private val allocation: Long
    private val coherent: Boolean

    init {
        require(size > 0) { "Buffer size must be positive" }
        device.checkThread()

        MemoryStack.stackPush().use { stack ->
            val info = VkBufferCreateInfo.calloc(stack).`sType$Default`()
                .size(size.toLong())
                .usage(usage)
                .sharingMode(VK_SHARING_MODE_EXCLUSIVE)

            val read = usage == VK_BUFFER_USAGE_TRANSFER_DST_BIT
            val access = if (read) VMA_ALLOCATION_CREATE_HOST_ACCESS_RANDOM_BIT else VMA_ALLOCATION_CREATE_HOST_ACCESS_SEQUENTIAL_WRITE_BIT
            val host = read || usage == VK_BUFFER_USAGE_TRANSFER_SRC_BIT
            val transfer = if (allowStaging) VMA_ALLOCATION_CREATE_HOST_ACCESS_ALLOW_TRANSFER_INSTEAD_BIT else 0
            val memory = VmaAllocationCreateInfo.calloc(stack)
                .usage(if (host) VMA_MEMORY_USAGE_AUTO_PREFER_HOST else VMA_MEMORY_USAGE_AUTO_PREFER_DEVICE)
                .flags(if (deviceOnly) 0 else VMA_ALLOCATION_CREATE_MAPPED_BIT or access or transfer)

            val buffer = stack.mallocLong(1)
            val block = stack.mallocPointer(1)
            val flags = stack.mallocInt(1)
            val details = VmaAllocationInfo.calloc(stack)
            vkCheck(vmaCreateBuffer(device.allocator, info, memory, buffer, block, details), "Allocate $size byte buffer")
            handle = buffer[0]
            allocation = block[0]
            allocatedBytes = details.size()
            mapping = MemoryUtil.memByteBufferSafe(details.pMappedData(), size)
            coherent = if (mapping == null) false else {
                vmaGetAllocationMemoryProperties(device.allocator, allocation, flags)
                flags[0] and VK_MEMORY_PROPERTY_HOST_COHERENT_BIT != 0
            }
        }
    }

    fun write(data: ByteBuffer, bytes: Int = data.remaining(), offset: Int = 0) {
        require(bytes in 0..data.remaining() && offset >= 0 && offset <= size - bytes) { "Invalid mapped buffer write" }
        if (bytes == 0) return
        mapped.put(offset, data, data.position(), bytes)
        flushRange(offset, bytes)
    }

    fun flush(bytes: Int) {
        require(bytes in 0..size) { "Flush exceeds mapped buffer capacity" }
        if (bytes > 0) flushRange(0, bytes)
    }

    private fun flushRange(offset: Int, bytes: Int) {
        if (coherent) return
        MemoryStack.stackPush().use { stack ->
            val starts = if (offset == 0) null else stack.longs(offset.toLong())
            // The pinned bindings expose VkResult on the batch API, not the single-allocation wrapper.
            val result = vmaFlushAllocations(device.allocator, stack.pointers(allocation), starts, stack.longs(bytes.toLong()))
            vkCheck(result, "Flush mapped buffer")
        }
    }

    fun invalidate() {
        invalidate(0, size)
    }

    fun invalidate(offset: Int, bytes: Int) {
        require(offset >= 0 && bytes >= 0 && offset <= size - bytes) { "Invalid mapped buffer read" }
        if (coherent || bytes == 0) return
        MemoryStack.stackPush().use { stack ->
            // VMA rounds the allocation-relative range to nonCoherentAtomSize as needed.
            val starts = if (offset == 0) null else stack.longs(offset.toLong())
            val sizes = if (bytes == size) null else stack.longs(bytes.toLong())
            vkCheck(vmaInvalidateAllocations(device.allocator, stack.pointers(allocation), starts, sizes), "Invalidate mapped buffer")
        }
    }

    override fun cleanup() {
        vmaDestroyBuffer(device.allocator, handle, allocation)
    }
}
