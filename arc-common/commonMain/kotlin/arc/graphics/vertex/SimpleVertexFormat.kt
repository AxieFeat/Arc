package arc.graphics.vertex

import kotlin.concurrent.Volatile

internal class SimpleVertexFormat : VertexFormat, VertexFormat.SnapshotSource {

    private val mutableElements = mutableListOf<VertexFormatElement>()
    private val mutableOffsets = mutableListOf<Int>()
    override val elements: List<VertexFormatElement> = View(mutableElements)
    override val offsets: List<Int> = View(mutableOffsets)
    override var nextOffset = 0
        private set
    override var normalElementOffset = -1
        private set

    private var hasPosition = false
    private var stableElements = true

    override val layoutSnapshot: VertexFormat? get() = if (stableElements) snapshot() else null

    @Volatile
    private var packed: PackedVertexFormat? = null

    override fun add(vertexFormatElement: VertexFormatElement) {
        if (vertexFormatElement.usage == VertexUsage.POSITION && hasPosition) return

        val size = vertexFormatElement.type.size.toLong() * vertexFormatElement.count
        require(size > 0 && size <= Int.MAX_VALUE - nextOffset) { "Invalid size for vertex element ${vertexFormatElement.name}: $size" }
        if (vertexFormatElement !is SimpleVertexFormatElement) stableElements = false
        mutableElements.add(vertexFormatElement)
        mutableOffsets.add(nextOffset)
        when (vertexFormatElement.usage) {
            VertexUsage.POSITION -> hasPosition = true
            VertexUsage.NORMAL -> normalElementOffset = nextOffset
            else -> Unit
        }
        nextOffset += size.toInt()
        packed = null
    }

    override fun contains(vertexFormatElement: VertexFormatElement): Boolean = vertexFormatElement in elements

    override fun getElement(index: Int): VertexFormatElement = elements[index]

    override fun getOffset(index: Int): Int = offsets[index]

    override fun getElementOffset(usage: VertexUsage): Int {
        for (index in elements.indices) {
            if (elements[index].usage == usage) return getOffset(index)
        }
        throw IllegalArgumentException("VertexUsage $usage not found in format")
    }

    override fun clear() {
        mutableElements.clear()
        mutableOffsets.clear()
        hasPosition = false
        stableElements = true
        normalElementOffset = -1
        nextOffset = 0
        packed = null
    }

    /** Concurrent readers of a finished format can share a snapshot. Mutating a format needs exclusive access. */
    fun snapshot(): PackedVertexFormat {
        if (!stableElements) return PackedVertexFormat(this)
        return packed ?: PackedVertexFormat(this).also { packed = it }
    }

    private class View<T>(private val source: List<T>) : AbstractList<T>(), RandomAccess {

        override val size get() = source.size
        override fun get(index: Int): T = source[index]
    }

    class Builder : VertexFormat.Builder {

        private val elements = mutableListOf<VertexFormatElement>()

        override fun add(vertexFormat: VertexFormatElement): VertexFormat.Builder {
            elements.add(vertexFormat)
            return this
        }

        override fun build(): VertexFormat {
            return SimpleVertexFormat().also { vertex ->
                elements.forEach { vertex.add(it) }
            }
        }
    }
}
