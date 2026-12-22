package arc.vk

import arc.annotations.InternalApi
import arc.graphics.BufferUsage
import arc.graphics.GraphicsBuffer
import arc.graphics.GraphicsDevice
import arc.graphics.StorageImage
import arc.util.pattern.Cleanable
import arc.vk.device.VulkanBuffer
import arc.vk.graphics.VkGraphicsBuffer
import arc.vk.graphics.VkGraphicsDevice
import arc.vk.graphics.VkStorageImage
import java.nio.ByteBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkBufferDeviceAddressInfo

/**
 * Driver-family SPI. Handles are borrowed only for the current device generation.
 */
@InternalApi
@Suppress("TooManyFunctions") // Expose the Vulkan interop operations through one adapter.
class VulkanAccess(owner: GraphicsDevice, version: Int) {

    private val context = (owner as VkGraphicsDevice).context
    private val gpu = context.gpu
    val handle get() = gpu.handle
    val physical get() = gpu.physical.handle

    /** Unique submission serial for the current frame's transient descriptor pools. */
    val recordingSerial get() = gpu.serial

    /**
     * Borrow the current frame's command buffer for immediate external recording. Reacquire it after any Arc draw or compute dispatch.
     * Native recording can replace graphics or compute state, including push constants.
     */
    val command get() = context.transferFrame.command.also { context.encoder.reset() }

    init {
        require(version == 1 && owner.capabilities.accelerationStructures)
        context.device.checkCurrent()
    }

    fun allocate(size: Long, usage: Int, mapped: Boolean = false): Allocation {
        require(size in 1..Int.MAX_VALUE)
        val flags = usage or VK.VK_BUFFER_USAGE_SHADER_DEVICE_ADDRESS_BIT
        return Allocation(VulkanBuffer(gpu, size.toInt(), flags, deviceOnly = !mapped))
    }

    inner class Allocation internal constructor(private val buffer: VulkanBuffer) : AutoCloseable {

        val handle = buffer.handle
        val address = address(handle)
        val size = buffer.size
        private var closed = false

        fun write(data: ByteBuffer) {
            check(!closed)
            buffer.write(data)
        }

        /**
         * Borrow the first [bytes] bytes of freshly allocated host-visible memory for a synchronous writer.
         * The view has native byte order and must not escape the callback. Publish only after success;
         * the caller must not record a GPU use of this allocation before the write has completed.
         */
        fun writeMapped(bytes: Int, writer: (ByteBuffer) -> Unit) {
            check(!closed)
            require(bytes in 0..size)
            val mapping = buffer.mapped
            writer(mapping.slice(0, bytes).order(mapping.order()))
            buffer.flush(bytes)
        }

        override fun close() {
            if (closed) return
            closed = true
            gpu.defer(buffer::cleanup)
        }
    }

    fun geometry(buffer: GraphicsBuffer, offset: Long, size: Long): Long {
        require(buffer is VkGraphicsBuffer && buffer.device === context.device && BufferUsage.ACCELERATION_STRUCTURE_INPUT in buffer.usage)
        buffer.requireInitialized(offset, size)
        return address(buffer.useHandle()) + offset
    }

    fun storage(buffer: GraphicsBuffer): Long {
        require(buffer is VkGraphicsBuffer && buffer.device === context.device && BufferUsage.STORAGE in buffer.usage)
        require(buffer.size <= context.capabilities.maxStorageBufferRange)
        buffer.requireInitialized(0, buffer.size)
        return buffer.useHandle()
    }

    fun storage(image: StorageImage): Long {
        require(image is VkStorageImage && image.resourceGeneration == context.resourceGeneration)
        return image.storage(command)
    }

    fun extent(image: StorageImage): Pair<Int, Int> {
        require(image is VkStorageImage && image.resourceGeneration == context.resourceGeneration)
        return image.width to image.height
    }

    fun publish(image: StorageImage) {
        (image as VkStorageImage).initialized = true
    }

    fun descriptorSet(stack: MemoryStack, layout: Long) = context.transferFrame.descriptors.allocate(stack, layout)

    fun track(resource: Cleanable) = gpu.track(resource)

    fun release(resource: Cleanable, destroy: () -> Unit) = gpu.release(resource, destroy)

    fun retire(destroy: () -> Unit) = gpu.defer(destroy)

    private fun address(buffer: Long): Long {
        MemoryStack.stackPush().use { stack ->
            val info = VkBufferDeviceAddressInfo.calloc(stack).`sType$Default`().buffer(buffer)
            return VK.vkGetBufferDeviceAddress(handle, info)
        }
    }
}
