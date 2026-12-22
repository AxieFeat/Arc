package arc.vk.shader

/** Immutable descriptor sets from one recording frame. Clear only when its native pools are reset. */
internal class FrameDescriptorCache {

    private val sets = HashMap<Key, Long>()

    inline fun getOrCreate(key: Key, create: () -> Long): Long {
        val previous = sets[key]
        if (previous != null) return previous
        val fresh = create()
        sets[key.snapshot()] = fresh
        return fresh
    }

    fun clear() {
        sets.clear()
    }

    /** Layout handle followed by resolved native descriptor fields, in binding order. */
    class Key private constructor(val data: LongArray) {

        constructor(bindings: Int, fields: Int) : this(LongArray(Math.addExact(1, Math.multiplyExact(bindings, fields))))

        fun snapshot() = Key(data.copyOf())

        override fun hashCode() = data.contentHashCode()

        override fun equals(other: Any?) = other is Key && data.contentEquals(other.data)
    }
}
