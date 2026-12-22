package arc.vk.graphics.vertex

import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkCommandBuffer

/** Requested vertex bindings are separate from recorded state: preparation may still fail before the draw. */
internal class VulkanGeometryBindings {

    // Pairs of native buffer handles and byte offsets. Higher slots survive draws with fewer streams.
    private var requested = LongArray(0)
    private var recorded = LongArray(0)
    private var limit = 0
    private var indexHandle = VK10.VK_NULL_HANDLE
    private var indexOffset = 0L
    private var indexType = 0

    fun prepare(streams: Int) {
        limit = Math.multiplyExact(streams, 2)
        if (limit > recorded.size) {
            requested = LongArray(limit)
            recorded = recorded.copyOf(limit)
        }
    }

    fun set(slot: Int, handle: Long, offset: Long = 0) {
        requested[slot * 2] = handle
        requested[slot * 2 + 1] = offset
    }

    fun bindSingle(command: VkCommandBuffer, stack: MemoryStack, handle: Long) {
        if (recorded.isNotEmpty() && recorded[0] == handle && recorded[1] == 0L) return
        prepare(1)
        set(0, handle)
        bind(command, stack)
    }

    fun bind(command: VkCommandBuffer, stack: MemoryStack) {
        var first = 0
        while (first < limit && unchanged(first)) {
            first += 2
        }
        if (first == limit) return
        var end = limit
        while (end > first + 2 && unchanged(end - 2)) {
            end -= 2
        }

        val count = (end - first) / 2
        val handles = stack.mallocLong(count)
        val offsets = stack.mallocLong(count)
        for (index in first until end step 2) {
            handles.put(requested[index])
            offsets.put(requested[index + 1])
        }
        VK10.vkCmdBindVertexBuffers(command, first / 2, handles.flip(), offsets.flip())
        requested.copyInto(recorded, first, first, end)
    }

    private fun unchanged(index: Int) = recorded[index] == requested[index] && recorded[index + 1] == requested[index + 1]

    fun bindIndices(command: VkCommandBuffer, handle: Long, offset: Long, type: Int) {
        if (handle == indexHandle && offset == indexOffset && type == indexType) return
        VK10.vkCmdBindIndexBuffer(command, handle, offset, type)
        indexHandle = handle
        indexOffset = offset
        indexType = type
    }

    fun reset() {
        recorded.fill(VK10.VK_NULL_HANDLE)
        indexHandle = VK10.VK_NULL_HANDLE
    }
}
