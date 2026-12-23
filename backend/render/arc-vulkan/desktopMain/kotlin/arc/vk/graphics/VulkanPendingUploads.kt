package arc.vk.graphics

import arc.vk.device.VulkanBuffer
import arc.vk.device.VulkanDevice
import java.nio.ByteBuffer
import org.lwjgl.vulkan.VK10.VK_BUFFER_USAGE_TRANSFER_SRC_BIT
import org.lwjgl.vulkan.VkCommandBuffer

/** Owns unsubmitted staging pages. Published pages become immutable until their frame fence retires. */
internal class VulkanPendingUploads(private val device: VulkanDevice, private val capacity: Int) {

    private class Span(val page: VulkanBuffer, val source: Int, val destination: Int, var bytes: Int) {

        val end get() = source + bytes

        /** Only the last span can be amended: an earlier overlapping write must never overtake a later one. */
        fun patch(data: ByteBuffer, offset: Int, length: Int): Boolean {
            val relative = offset - destination
            if (relative !in 0..bytes) return false
            val start = source + relative
            if (length > page.size - start) return false
            page.mapped.put(start, data, data.position(), length)
            bytes = maxOf(bytes, relative + length)
            return true
        }
    }

    private val spans = ArrayList<Span>()
    val isEmpty get() = spans.isEmpty()

    fun write(data: ByteBuffer, offset: Int, bytes: Int) {
        val tail = spans.lastOrNull()
        val replace = bytes == capacity
        if (!replace && tail != null) {
            if (tail.patch(data, offset, bytes)) return
            if (bytes <= tail.page.size - tail.end) {
                tail.page.mapped.put(tail.end, data, data.position(), bytes)
                spans.add(Span(tail.page, tail.end, offset, bytes))
                return
            }
        }

        // A single isolated write reserves only its exact size. A burst packs subsequent writes into bounded pages.
        val reserve = if (tail == null || replace) bytes else {
            val doubled = minOf(tail.page.size, MAX_PAGE_BYTES / 2) * 2
            maxOf(bytes, minOf(capacity, maxOf(MIN_PAGE_BYTES, doubled)))
        }
        val fresh = VulkanBuffer(device, reserve, VK_BUFFER_USAGE_TRANSFER_SRC_BIT)
        try {
            fresh.mapped.put(0, data, data.position(), bytes)
            if (replace) clear()
            spans.add(Span(fresh, 0, offset, bytes))
        } catch (failure: Throwable) {
            fresh.cleanup()
            throw failure
        }
    }

    fun record(command: VkCommandBuffer, target: VkGraphicsBuffer) {
        // Flush the whole written prefix before recording any transfers, including on noncoherent heaps.
        eachPage { page, used -> page.flush(used) }
        with(target) {
            for (index in spans.indices) {
                val span = spans[index]
                command.copyFrom(span.page.handle, span.source.toLong(), null, span.destination.toLong(), span.bytes.toLong())
            }
        }
        eachPage { page, _ -> device.defer(page::cleanup) }
        spans.clear()
    }

    fun clear() {
        eachPage { page, _ -> page.cleanup() }
        spans.clear()
    }

    private inline fun eachPage(block: (VulkanBuffer, Int) -> Unit) {
        for (index in spans.indices) {
            val span = spans[index]
            if (index == spans.lastIndex || spans[index + 1].page !== span.page) block(span.page, span.end)
        }
    }

    private companion object {

        const val MIN_PAGE_BYTES = 64
        const val MAX_PAGE_BYTES = 4 * 1024
    }
}
