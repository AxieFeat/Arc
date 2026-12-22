package arc.font

/** Integer lookup over the atlas's stable entry list. Aliases keep the first entry in input order. */
internal class BitmapGlyphIndex<T : Any>(private val entries: List<T>, key: (T) -> Int) {

    private val first: Int
    private val last: Int
    private val slots: IntArray
    private val links: LongArray

    init {
        var minimum = Int.MAX_VALUE
        var maximum = Int.MIN_VALUE
        for (entry in entries) {
            val value = key(entry)
            minimum = minOf(minimum, value)
            maximum = maxOf(maximum, value)
        }
        first = minimum
        last = maximum
        val span = if (entries.isEmpty()) 0L else last.toLong() - first + 1
        if (span <= Int.MAX_VALUE && span <= 2L * entries.size) {
            slots = IntArray(span.toInt())
            links = NO_LINKS
            entries.forEachIndexed { index, entry ->
                val slot = key(entry) - first
                if (slots[slot] == 0) slots[slot] = index + 1
            }
        } else {
            slots = IntArray(entries.size.takeHighestOneBit())
            links = LongArray(entries.size)
            // High word: signed lookup key. Low word: next entry plus one, or zero to end the chain.
            // Insert in reverse so the earliest alias is checked first.
            for (index in entries.indices.reversed()) {
                val value = key(entries[index])
                val slot = bucket(value)
                links[index] = (value.toLong() shl Int.SIZE_BITS) or slots[slot].toLong()
                slots[slot] = index + 1
            }
        }
    }

    operator fun get(key: Int): T? {
        if (key < first || key > last) return null
        val slot = if (links.isEmpty()) slots[key - first] else sparseSlot(key)
        return if (slot == 0) null else entries[slot - 1]
    }

    private fun sparseSlot(key: Int): Int {
        var slot = slots[bucket(key)]
        while (slot != 0) {
            val link = links[slot - 1]
            if ((link shr Int.SIZE_BITS).toInt() == key) return slot
            slot = link.toInt()
        }
        return 0
    }

    private fun bucket(key: Int): Int {
        // Fold high bits back into the low bucket bits for widely spaced icon code points.
        val spread = key * BUCKET_STEP
        return (spread xor (spread ushr HALF_WORD)) and (slots.size - 1)
    }

    private companion object {

        const val BUCKET_STEP = -1_640_531_527
        const val HALF_WORD = Int.SIZE_BITS / 2
        val NO_LINKS = LongArray(0)
    }
}
