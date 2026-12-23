package arc.vk.graphics

import arc.graphics.GpuTimer
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10 as VK
import org.lwjgl.vulkan.VkQueryPoolCreateInfo

/**
 * Read a slot only after its owning submission completes. Earlier contents can still be available before reset.
 */
internal class VkGpuTimer(capacity: Int) : VkResource(), GpuTimer {

    private val pool: Long
    private val serials: LongArray
    private val mask = -1L ushr (Long.SIZE_BITS - device.physical.timestampBits)
    private val period = device.physical.limits.timestampPeriod().toDouble()
    private var first = 0
    private var size = 0
    private var recording = -1

    init {
        require(capacity in 1..Int.MAX_VALUE / 2)
        serials = LongArray(capacity)
        MemoryStack.stackPush().use { stack ->
            val info = VkQueryPoolCreateInfo.calloc(stack).`sType$Default`()
                .queryType(VK.VK_QUERY_TYPE_TIMESTAMP)
                .queryCount(capacity * 2)
            val result = stack.mallocLong(1)
            vkCheck(VK.vkCreateQueryPool(device.handle, info, null, result), "Create timestamp pool")
            pool = result[0]
        }
        device.track(this)
    }

    override fun begin(): Boolean {
        checkOpen()
        check(recording == -1)
        if (size == serials.size) return false
        val command = context.transferFrame.command
        val index = (first + size) % serials.size
        VK.vkCmdResetQueryPool(command, pool, index * 2, 2)
        VK.vkCmdWriteTimestamp(command, VK.VK_PIPELINE_STAGE_TOP_OF_PIPE_BIT, pool, index * 2)
        serials[index] = device.serial
        recording = index
        return true
    }

    override fun end() {
        checkOpen()
        check(recording >= 0 && serials[recording] == device.serial)
        val command = context.transferFrame.command
        VK.vkCmdWriteTimestamp(command, VK.VK_PIPELINE_STAGE_BOTTOM_OF_PIPE_BIT, pool, recording * 2 + 1)
        recording = -1
        size++
    }

    override fun poll(): Long? {
        checkOpen()
        if (size == 0 || !context.isSubmissionComplete(serials[first])) return null
        MemoryStack.stackPush().use { stack ->
            val result = stack.mallocLong(2)
            val status = VK.vkGetQueryPoolResults(device.handle, pool, first * 2, 2, result, Long.SIZE_BYTES.toLong(), VK.VK_QUERY_RESULT_64_BIT)
            if (status == VK.VK_NOT_READY) return null
            vkCheck(status, "Read timestamp pair")
            first = (first + 1) % serials.size
            size--
            return (((result[1] - result[0]) and mask) * period).toLong()
        }
    }

    override fun destroy() = VK.vkDestroyQueryPool(device.handle, pool, null)
}
