package arc.graphics

/**
 * Sorted, disjoint half-open byte ranges. Callers validate offsets against the backing allocation.
 * Appending to the last range or writing into it needs no search or new range object.
 */
internal class InitializedByteRanges {

    private var bounds = EMPTY
    private var used = 0

    fun contains(start: Long, end: Long): Boolean {
        if (start == end) return true
        if (used == 0 || start < bounds[0] || end > bounds[used - 1]) return false
        if (start >= bounds[used - 2]) return true

        return start >= bounds[firstEndingAtLeast(end)]
    }

    fun add(start: Long, end: Long) {
        if (start == end) return
        if (used == 0 || start > bounds[used - 1]) {
            insert(used, start, end)
            return
        }
        if (start >= bounds[used - 2]) {
            bounds[used - 1] = maxOf(bounds[used - 1], end)
            return
        }

        val first = firstEndingAtLeast(start)
        if (end < bounds[first]) {
            insert(first, start, end)
            return
        }

        var after = first + 2
        while (after < used && bounds[after] <= end) {
            after += 2
        }
        bounds[first] = minOf(start, bounds[first])
        bounds[first + 1] = maxOf(end, bounds[after - 1])
        if (after > first + 2) {
            bounds.copyInto(bounds, first + 2, after, used)
            used -= after - (first + 2)
        }
    }

    /** Returns the start index of the first range ending at or beyond [offset]. */
    private fun firstEndingAtLeast(offset: Long): Int {
        var low = 0
        var high = used / 2
        while (low < high) {
            val middle = low + (high - low) / 2
            if (bounds[middle * 2 + 1] < offset) low = middle + 1 else high = middle
        }
        return low * 2
    }

    private fun insert(index: Int, start: Long, end: Long) {
        if (used == bounds.size) {
            val capacity = maxOf(2, minOf(used, Int.MAX_VALUE / 2) * 2)
            check(capacity > used) { "Too many disjoint initialized byte ranges" }
            bounds = bounds.copyOf(capacity)
        }
        if (index != used) bounds.copyInto(bounds, index + 2, index, used)
        bounds[index] = start
        bounds[index + 1] = end
        used += 2
    }

    private companion object {

        val EMPTY = LongArray(0)
    }
}
