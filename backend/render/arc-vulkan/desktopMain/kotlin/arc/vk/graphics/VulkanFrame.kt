package arc.vk.graphics

import arc.util.pattern.Cleanable
import arc.vk.device.VulkanBuffer
import arc.vk.device.VulkanDevice
import arc.vk.shader.VulkanDescriptors
import arc.vk.util.VkUtils.vkCheck
import arc.vk.window.VulkanSwapchain
import java.nio.ByteBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkCommandBufferBeginInfo
import org.lwjgl.vulkan.VkCommandPoolCreateInfo
import org.lwjgl.vulkan.VkFenceCreateInfo
import org.lwjgl.vulkan.VkSubmitInfo

internal class VulkanFrame(private val device: VulkanDevice) : Cleanable {

    private var pool = VK10.VK_NULL_HANDLE
    private var fence = VK10.VK_NULL_HANDLE
    private var serial = 0L
    var submitted = 0L
        private set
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
                .flags(VK10.VK_COMMAND_POOL_CREATE_TRANSIENT_BIT)

            vkCheck(VK10.vkCreateCommandPool(device.handle, info, null, result), "Create frame command pool")
            pool = result[0]

            try {
                command = device.allocateCommand(stack, pool)
                val create = VkFenceCreateInfo.calloc(stack).`sType$Default`().flags(VK10.VK_FENCE_CREATE_SIGNALED_BIT)
                vkCheck(VK10.vkCreateFence(device.handle, create, null, result), "Create frame fence")
                fence = result[0]
                available = device.createSemaphore()
            } catch (failure: Throwable) {
                VK10.vkDestroyFence(device.handle, fence, null)
                VK10.vkDestroyCommandPool(device.handle, pool, null)
                throw failure
            }
        }
    }

    fun complete(ticket: Long, wait: Boolean): Boolean {
        if (ticket <= device.completed) return true
        if (ticket > submitted) {
            check(!wait) { "Submit the frame before reading the buffer" }
            return false
        }

        val result = if (wait) VK10.vkWaitForFences(device.handle, fence, true, -1L) else VK10.vkGetFenceStatus(device.handle, fence)
        if (result == VK10.VK_NOT_READY || result == VK10.VK_TIMEOUT) return false
        vkCheck(result, "Check frame completion")
        device.completed = maxOf(device.completed, submitted)
        return true
    }

    fun waitForFrame() {
        vkCheck(VK10.vkWaitForFences(device.handle, fence, true, -1L), "Wait for frame")
        device.completed = maxOf(device.completed, serial)
        vkCheck(VK10.vkResetCommandPool(device.handle, pool, 0), "Reset frame command pool")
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
            val info = VkCommandBufferBeginInfo.calloc(stack).`sType$Default`().flags(VK10.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)
            vkCheck(VK10.vkBeginCommandBuffer(command, info), "Begin frame")
        }
        return target
    }

    /**
     * Both queues belong to the same family. The frame fence also retires the compute work.
     *
     * @param stack Temporary native storage for this submission.
     * @param record Callback that records work within the active scope.
     */
    fun compute(stack: MemoryStack, record: (VkCommandBuffer) -> Unit) {
        val queue = checkNotNull(device.compute)
        // The frame fence protects both the command pool reset and binary semaphore reuse.
        if (pending == batches.size) batches += ComputeBatch(device.allocateCommand(stack, pool), device.createSemaphore())
        val batch = batches[pending]
        val buffer = batch.command
        val begin = VkCommandBufferBeginInfo.calloc(stack).`sType$Default`().flags(VK10.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)
        vkCheck(VK10.vkBeginCommandBuffer(buffer, begin), "Begin compute work")
        record(buffer)
        vkCheck(VK10.vkEndCommandBuffer(buffer), "End compute work")

        val submit = VkSubmitInfo.calloc(stack).`sType$Default`()
            .pCommandBuffers(stack.pointers(buffer))
            .pSignalSemaphores(stack.longs(batch.signal))
        vkCheck(VK10.vkQueueSubmit(queue, submit, VK10.VK_NULL_HANDLE), "Submit compute work")
        pending++
    }

    fun submit(swapchain: VulkanSwapchain) {
        descriptors.flush()
        swapchain.blit(command, checkNotNull(screen).color)
        vkCheck(VK10.vkEndCommandBuffer(command), "End frame")

        MemoryStack.stackPush().use { stack ->
            val signals = stack.mallocLong(1 + pending).put(available)
            val stages = stack.mallocInt(1 + pending).put(VK10.VK_PIPELINE_STAGE_TRANSFER_BIT)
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

            vkCheck(VK10.vkResetFences(device.handle, fence), "Reset frame fence")
            vkCheck(VK10.vkQueueSubmit(device.graphics, submit, fence), "Submit frame")
            pending = 0
            submitted = serial
        }
    }

    fun readPixels(save: (Int, Int, ByteBuffer) -> Unit) {
        val image = checkNotNull(screen).color
        val size = Math.multiplyExact(Math.multiplyExact(image.width, image.height), 4)
        VulkanBuffer(device, size, VK10.VK_BUFFER_USAGE_TRANSFER_DST_BIT).use { buffer ->
            MemoryStack.stackPush().use { stack ->
                val copy = device.allocateCommand(stack, pool)
                try {
                    val begin = VkCommandBufferBeginInfo.calloc(stack).`sType$Default`().flags(VK10.VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT)
                    vkCheck(VK10.vkBeginCommandBuffer(copy, begin), "Begin screenshot")
                    image.copyToHost(stack, copy, buffer)
                    vkCheck(VK10.vkEndCommandBuffer(copy), "End screenshot")

                    val submit = VkSubmitInfo.calloc(stack).`sType$Default`().pCommandBuffers(stack.pointers(copy))
                    vkCheck(VK10.vkQueueSubmit(device.graphics, submit, VK10.VK_NULL_HANDLE), "Submit screenshot")
                    vkCheck(VK10.vkQueueWaitIdle(device.graphics), "Wait for screenshot")
                    // A newer frame may already be recording, but only submitted work is known to have finished.
                    device.completed = maxOf(device.completed, submitted)
                    buffer.invalidate()
                    save(image.width, image.height, buffer.mapped)
                } finally {
                    VK10.vkFreeCommandBuffers(device.handle, pool, copy)
                }
            }
        }
    }

    private fun releaseRetired() {
        // Disposing a resource may retire the buffers and views it owns.
        var index = 0
        while (index < retired.size) {
            retired[index++]()
        }
        retired.clear()
    }

    override fun cleanup() {
        releaseRetired()
        batches.forEach { VK10.vkDestroySemaphore(device.handle, it.signal, null) }
        VK10.vkDestroyCommandPool(device.handle, pool, null)
        descriptors.cleanup()
        screen?.cleanup()
        VK10.vkDestroyFence(device.handle, fence, null)
        VK10.vkDestroySemaphore(device.handle, available, null)
    }
}
