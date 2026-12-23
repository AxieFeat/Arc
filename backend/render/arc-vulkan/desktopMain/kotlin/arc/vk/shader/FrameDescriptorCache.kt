package arc.vk.shader

/** Immutable descriptor sets from one recording frame. Clear only when its native pools are reset. */
internal class FrameDescriptorCache {

    private val sets = HashMap<Signature, Recorded>()
    // A program remembers one immutable signature and a token, not this cache or the rest of the frame.
    private val identity = Any()
    private var generation = 0L

    inline fun getOrCreate(key: Key, create: () -> Long): Long {
        val current = key.isCurrent(identity, generation)
        val recent = if (current && key.steady) key.recent else null
        if (recent != null && recent.equals(key)) return recent.set

        val result = sets[key] ?: key.snapshot(create()).also { sets[it] = it }
        key.remember(identity, generation, result, current)
        return result.set
    }

    fun clear() {
        sets.clear()
        generation++
    }

    /** Layout handle followed by resolved native descriptor fields, in binding order. */
    open class Signature(protected val words: LongArray) {

        override fun hashCode() = words.contentHashCode()

        override fun equals(other: Any?) = other is Signature && words.contentEquals(other.words)
    }

    class Recorded(words: LongArray, val set: Long) : Signature(words)

    class Key(bindings: Int, fields: Int) : Signature(LongArray(Math.addExact(1, Math.multiplyExact(bindings, fields)))) {

        val data get() = words
        var recent: Recorded? = null
            private set
        var steady = true
            private set
        private var owner: Any? = null
        private var version = -1L

        fun isCurrent(identity: Any, generation: Long) = owner === identity && version == generation

        fun remember(identity: Any, generation: Long, result: Recorded, current: Boolean) {
            // Do not repeatedly scan a wide near-match when every draw changes its descriptors.
            steady = !current || recent === result
            if (!current) {
                owner = identity
                version = generation
            }
            recent = result
        }

        fun snapshot(set: Long) = Recorded(words.copyOf(), set)
    }
}
