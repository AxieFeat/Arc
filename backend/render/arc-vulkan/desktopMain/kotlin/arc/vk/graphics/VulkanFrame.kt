package arc.vk.graphics

import arc.util.pattern.Cleanable
import arc.vk.device.VulkanBuffer
import arc.vk.device.VulkanDevice
import arc.vk.shader.VulkanDescriptors
import arc.vk.util.VkUtils.vkCheck
import arc.vk.window.VulkanSwapchain
import java.nio.ByteBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_ACCESS_HOST_READ_BIT
import org.lwjgl.vulkan.VK10.VK_ACCESS_TRANSFER_WRITE_BIT
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT
import org.lwjgl.vulkan.VK10.VK_COMMAND_BUFFER_LEVEL_PRIMARY
import org.lwjgl.vulkan.VK10.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT
import org.lwjgl.vulkan.VK10.VK_COMMAND_POOL_CREATE_TRANSIENT_BIT
import org.lwjgl.vulkan.VK10.VK_FENCE_CREATE_SIGNALED_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE
import org.lwjgl.vulkan.VK10.VK_TIMEOUT
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_HOST_BIT
import org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_TRANSFER_BIT
import org.lwjgl.vulkan.VK10.vkAllocateCommandBuffers
import org.lwjgl.vulkan.VK10.vkBeginCommandBuffer
import org.lwjgl.vulkan.VK10.vkCmdCopyImageToBuffer
import org.lwjgl.vulkan.VK10.vkCmdPipelineBarrier
import org.lwjgl.vulkan.VK10.vkCreateCommandPool
import org.lwjgl.vulkan.VK10.vkCreateFence
import org.lwjgl.vulkan.VK10.vkDestroyCommandPool
import org.lwjgl.vulkan.VK10.vkDestroyFence
import org.lwjgl.vulkan.VK10.vkDestroySemaphore
import org.lwjgl.vulkan.VK10.vkEndCommandBuffer
import org.lwjgl.vulkan.VK10.vkFreeCommandBuffers
import org.lwjgl.vulkan.VK10.vkQueueSubmit
import org.lwjgl.vulkan.VK10.vkQueueWaitIdle
import org.lwjgl.vulkan.VK10.vkResetCommandPool
import org.lwjgl.vulkan.VK10.vkResetFences
import org.lwjgl.vulkan.VK10.vkWaitForFences
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkCommandBufferAllocateInfo
import org.lwjgl.vulkan.VkCommandBufferBeginInfo
import org.lwjgl.vulkan.VkCommandPoolCreateInfo
import org.lwjgl.vulkan.VkFenceCreateInfo
import org.lwjgl.vulkan.VkMemoryBarrier
import org.lwjgl.vulkan.VkSubmitInfo

internal class VulkanFrame(private val device: VulkanDevice) : Cleanable {

    private var pool = VK_NULL_HANDLE
    private var fence = VK_NULL_HANDLE
    private var serial = 0L
    private var submitted = 0L
    private val retired = mutableListOf<() -> Unit>()

    private class ComputeBatch(val command: VkCommandBuffer, val signal: Long)

    private val batches = mutableListOf<ComputeBatch>()
    private var pending = 0
    val descriptors = VulkanDescriptors(device)
    val available: Long
    val command: VkCommandBuffer
    private var screen: VulkanAttachments? = null

    init {
        MemoryStack.stackPush().use { stack ->
            val result = stack.mallocLong(1)
            val info = VkCommandPoolCreateInfo.calloc(stack).`sType$Default`()
                .queueFamilyIndex(device.physical.graphics)
                .flags(VK_COMMAND_POOL_CREATE_TRANSIENT_BIT)

            vkCheck(vkCreateCommandPool(device.handle, info, null, result), "Create frame command pool")
            pool = result[0]

            try {
                command = allocate(stack)
                val create = VkFenceCreateInfo.calloc(stack).`sType$Default`().flags(VK_FENCE_CREATE_SIGNALED_BIT)
                vkCheck(vkCreateFence(device.handle, create, null, result), "Create frame fence")
                fence = result[0]
                available = device.createSemaphore()
            } catch (failure: Throwable) {
                vkDestroyFence(device.handle, fence, null)
                vkDestroyCommandPool(device.handle, pool, null)
                throw failure
            }
        }
    }

    private fun allocate(stack: MemoryStack): VkCommandBuffer {
        val info = VkCommandBufferAllocateInfo.calloc(stack).`sType$Default`()
            .commandPool(pool)
            .level(VK_COMMAND_BUFFER_LEVEL_PRIMARY)
            .commandBufferCount(1)
        val pointer = stack.mallocPointer(1)
        vkCheck(vkAllocateCommandBuffers(device.handle, info, pointer), "Allocate command buffer")
        return VkCommandBuffer(pointer[0], device.handle)
    }

    fun complete(ticket: Long, wait: Boolean): Boolean {
        if (ticket <= device.completed) return true
        if (ticket > submitted) {
            check(!wait) { "Submit the frame before reading the buffer" }
            return false
        }

        val result = vkWaitForFences(device.handle, fence, true, if (wait) -1L else 0L)
        if (result == VK_TIMEOUT) return false
        vkCheck(result, "Wait for readback")
        device.completed = maxOf(device.completed, submitted)
        return true
    }

    fun waitForFrame() {
        vkCheck(vkWaitForFences(device.handle, fence, true, -1L), "Wait for frame")
        device.completed = maxOf(device.completed, serial)
        vkCheck(vkResetCommandPool(device.handle, pool, 0), "Reset frame command pool")
        descriptors.reset()
        releaseRetired()
    }

    fun begin(swapchain: VulkanSwapchain, pass: VulkanPass): VulkanAttachments {
        var target = screen
        if (target == null || target.width != swapchain.width || target.height != swapchain.height) {
            val replacement = VulkanAttachments(device, pass, swapchain.width, swapchain.height)
            target?.cleanup()
            screen = replacement
            target = replacement
        }

        device.retirement = retired
        serial = ++device.serial
        MemoryStack.stackPush().use { stack ->
            val info = VkCommandBufferBeginInfo.calloc(stack).`sType$Default`().flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)
            vkCheck(vkBeginCommandBuffer(command, info), "Begin frame")
        }
        return target
    }

    /** Both queues belong to the same family. The frame fence also retires the compute work. */
    fun compute(stack: MemoryStack, record: (VkCommandBuffer) -> Unit) {
        val queue = checkNotNull(device.compute)
        // The frame fence protects both the command pool reset and binary semaphore reuse.
        if (pending == batches.size) batches += ComputeBatch(allocate(stack), device.createSemaphore())
        val batch = batches[pending]
        val buffer = batch.command
        val begin = VkCommandBufferBeginInfo.calloc(stack).`sType$Default`().flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)
        vkCheck(vkBeginCommandBuffer(buffer, begin), "Begin compute work")
        record(buffer)
        vkCheck(vkEndCommandBuffer(buffer), "End compute work")

        val submit = VkSubmitInfo.calloc(stack).`sType$Default`()
            .pCommandBuffers(stack.pointers(buffer))
            .pSignalSemaphores(stack.longs(batch.signal))
        vkCheck(vkQueueSubmit(queue, submit, VK_NULL_HANDLE), "Submit compute work")
        pending++
    }

    fun submit(swapchain: VulkanSwapchain) {
        descriptors.flush()
        swapchain.blit(command, checkNotNull(screen).color)
        vkCheck(vkEndCommandBuffer(command), "End frame")

        MemoryStack.stackPush().use { stack ->
            val signals = stack.mallocLong(1 + pending).put(available)
            val stages = stack.mallocInt(1 + pending).put(VK_PIPELINE_STAGE_TRANSFER_BIT)
            for (index in 0 until pending) {
                signals.put(batches[index].signal)
                stages.put(org.lwjgl.vulkan.VK10.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT)
            }
            val submit = VkSubmitInfo.calloc(stack).`sType$Default`()
                .waitSemaphoreCount(1 + pending)
                .pWaitSemaphores(signals.flip())
                .pWaitDstStageMask(stages.flip())
                .pCommandBuffers(stack.pointers(command))
                .pSignalSemaphores(stack.longs(swapchain.ready))

            vkCheck(vkResetFences(device.handle, fence), "Reset frame fence")
            vkCheck(vkQueueSubmit(device.graphics, submit, fence), "Submit frame")
            pending = 0
            submitted = serial
        }
    }

    fun readPixels(save: (Int, Int, ByteBuffer) -> Unit) {
        val image = checkNotNull(screen).color
        val size = Math.multiplyExact(Math.multiplyExact(image.width, image.height), 4)
        VulkanBuffer(device, size, VK_BUFFER_USAGE_TRANSFER_DST_BIT).use { buffer ->
            MemoryStack.stackPush().use { stack ->
                val copy = allocate(stack)
                try {
                    val begin = VkCommandBufferBeginInfo.calloc(stack).`sType$Default`().flags(VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)
                    vkCheck(vkBeginCommandBuffer(copy, begin), "Begin screenshot")
                    image.transition(copy, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL)
                    vkCmdCopyImageToBuffer(copy, image.handle, VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL, buffer.handle, image.copyRegion(stack))
                    val barrier = VkMemoryBarrier.calloc(1, stack).`sType$Default`()
                        .srcAccessMask(VK_ACCESS_TRANSFER_WRITE_BIT)
                        .dstAccessMask(VK_ACCESS_HOST_READ_BIT)
                    vkCmdPipelineBarrier(copy, VK_PIPELINE_STAGE_TRANSFER_BIT, VK_PIPELINE_STAGE_HOST_BIT, 0, barrier, null, null)
                    vkCheck(vkEndCommandBuffer(copy), "End screenshot")

                    val submit = VkSubmitInfo.calloc(stack).`sType$Default`().pCommandBuffers(stack.pointers(copy))
                    vkCheck(vkQueueSubmit(device.graphics, submit, VK_NULL_HANDLE), "Submit screenshot")
                    vkCheck(vkQueueWaitIdle(device.graphics), "Wait for screenshot")
                    buffer.invalidate()
                    save(image.width, image.height, buffer.mapped)
                } finally {
                    vkFreeCommandBuffers(device.handle, pool, copy)
                }
            }
        }
    }

    private fun releaseRetired() {
        // Disposing a resource may retire the buffers and views it owns.
        var index = 0
        while (index < retired.size) retired[index++]()
        retired.clear()
    }

    override fun cleanup() {
        releaseRetired()
        batches.forEach { vkDestroySemaphore(device.handle, it.signal, null) }
        vkDestroyCommandPool(device.handle, pool, null)
        descriptors.cleanup()
        screen?.cleanup()
        vkDestroyFence(device.handle, fence, null)
        vkDestroySemaphore(device.handle, available, null)
    }
}
