package arc.graphics

import arc.graphics.vertex.VertexLayout

/** Native names and byte offsets captured by one VAO. Only frozen copies go in the device cache. */
internal class VertexArrayKey private constructor(private val buffers: IntArray, private val offsets: LongArray) {

    private var layout: VertexLayout? = null
    private var hash = 0
    var index = 0
        private set
    var size = 0
        private set

    fun buffer(slot: Int) = buffers[slot]

    fun offset(slot: Int) = offsets[slot]

    fun references(name: Int): Boolean {
        if (index == name) return true
        for (slot in 0 until size) {
            if (buffers[slot] == name) return true
        }
        return false
    }

    override fun hashCode() = hash

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VertexArrayKey || hash != other.hash) return false
        if (index != other.index || size != other.size) return false
        for (slot in 0 until size) {
            if (buffers[slot] != other.buffers[slot] || offsets[slot] != other.offsets[slot]) return false
        }
        return layout === other.layout || layout == other.layout
    }

    /** Mutable comparison key; grow only when a draw uses more streams than the previous high-water mark. */
    class Lookup {

        var key = VertexArrayKey(IntArray(0), LongArray(0))
            private set
        private var layoutHash = 0

        fun start(layout: VertexLayout, index: Int) {
            val count = layout.streams.size
            if (count > key.buffers.size) key = VertexArrayKey(IntArray(count), LongArray(count))
            if (layout !== key.layout) {
                key.layout = layout
                layoutHash = layout.hashCode()
            }
            key.index = index
            key.size = 0
            key.hash = layoutHash * HASH_FACTOR + index
        }

        fun add(buffer: Int, offset: Long) {
            val slot = key.size++
            key.buffers[slot] = buffer
            key.offsets[slot] = offset
            key.hash = (key.hash * HASH_FACTOR + buffer) * HASH_FACTOR + offset.hashCode()
        }

        fun freeze() = VertexArrayKey(key.buffers.copyOf(key.size), key.offsets.copyOf(key.size)).also {
            it.layout = key.layout
            it.index = key.index
            it.size = key.size
            it.hash = key.hash
        }
    }

    private companion object {

        const val HASH_FACTOR = 31
    }
}
