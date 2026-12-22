package arc.graphics

import arc.annotations.InternalApi

/** An immediate backend's snapshot of indexed buffer names and their optional byte ranges. */
@InternalApi
class IndexedBufferBindings @PublishedApi internal constructor(
    @PublishedApi internal val names: IntArray,
    @PublishedApi internal val ranges: LongArray?,
) {

    /** Restores every slot, including names that were zero before the pass. */
    inline fun restore(bindBase: (Int, Int) -> Unit, bindRange: (Int, Int, Long, Long) -> Unit) {
        val savedRanges = ranges
        for (index in names.indices) {
            val name = names[index]
            val range = index * 2
            val size = savedRanges?.get(range + 1) ?: 0L
            if (savedRanges != null && size > 0) {
                bindRange(index, name, savedRanges[range], size)
            } else {
                bindBase(index, name)
            }
        }
    }

    companion object {

        /**
         * Captures [count] native binding slots. An unbound slot has no range: neither its
         * offset nor its size is queried. When every slot is empty only the names array is needed.
         */
        inline fun capture(count: Int, name: (Int) -> Int, start: (Int) -> Long, size: (Int) -> Long): IndexedBufferBindings {
            require(count in 0..Int.MAX_VALUE / 2) { "Invalid indexed binding count: $count" }
            val names = IntArray(count)
            var ranges: LongArray? = null
            for (index in names.indices) {
                val buffer = name(index)
                names[index] = buffer
                if (buffer != 0) {
                    val savedRanges = ranges ?: LongArray(count * 2).also { ranges = it }
                    savedRanges[index * 2] = start(index)
                    savedRanges[index * 2 + 1] = size(index)
                }
            }
            return IndexedBufferBindings(names, ranges)
        }
    }
}
