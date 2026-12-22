package arc.vk.shader

import arc.util.pattern.Cleanable

/** Frame-local mapped pages. Reset only after the frame fence has signaled. */
internal class UniformPages<T>(
    private val pageSize: Int,
    alignment: Long,
    private val create: (Int) -> T,
    private val flushPage: (T, Int) -> Unit,
    private val release: (T) -> Unit
) : Cleanable {

    private class Entry<T>(val resource: T, val capacity: Int)

    private val pages = ArrayList<Entry<T>>()
    private val mask = alignment - 1
    private var index = 0
    private var end = 0

    val current: T get() = pages[index].resource

    init {
        require(pageSize > 0) { "Uniform page size must be positive" }
        require(alignment > 0 && alignment and mask == 0L) { "Uniform offset alignment must be a positive power of two" }
    }

    /** Reserve [bytes] in [current], returning its aligned dynamic offset without allocating a slice object. */
    fun reserve(bytes: Int): Int {
        require(bytes > 0) { "Uniform slice size must be positive" }
        val active = pages.getOrNull(index)
        if (active != null) {
            val aligned = (end.toLong() + mask) and mask.inv()
            if (aligned <= active.capacity.toLong() - bytes) {
                val start = aligned.toInt()
                end = start + bytes
                return start
            }
            if (end > 0) {
                flushPage(active.resource, end)
                index++
                end = 0
            }
        }

        // Later cached pages were not referenced this frame. Grow an undersized page only after allocation succeeds.
        val next = pages.getOrNull(index)
        if (next == null || next.capacity < bytes) {
            val capacity = maxOf(pageSize, bytes)
            val fresh = Entry(create(capacity), capacity)
            if (next == null) {
                pages.add(fresh)
            } else {
                pages[index] = fresh
                release(next.resource)
            }
        }
        end = bytes
        return 0
    }

    fun flush() {
        if (end > 0) flushPage(current, end)
    }

    fun reset() {
        index = 0
        end = 0
    }

    override fun cleanup() {
        for (page in pages) {
            release(page.resource)
        }
        pages.clear()
        reset()
    }
}
