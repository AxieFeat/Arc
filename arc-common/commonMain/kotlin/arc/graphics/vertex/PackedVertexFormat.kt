package arc.graphics.vertex

/**
 * A read-only layout shared by the CPU packer and its uploaded buffers. Attribute order is the
 * declaration order, even if a custom format stores its bytes in a different order.
 */
internal class PackedVertexFormat(source: VertexFormat) : VertexFormat, VertexFormat.SnapshotSource {

    override val layoutSnapshot: VertexFormat get() = this
    override val nextOffset = source.nextOffset
    override val elements = buildList {
        for (index in 0 until source.count) {
            val element = source.getElement(index)
            val snapshot = if (element is SimpleVertexFormatElement) {
                element
            } else {
                SimpleVertexFormatElement(element.name, element.index, element.type, element.usage, element.count)
            }
            add(snapshot)
        }
    }

    private val positions = IntArray(elements.size) { source.getOffset(it) }
    override val offsets: List<Int> = positions.asList()

    override val normalElementOffset: Int = elements.indexOfLast { it.usage == VertexUsage.NORMAL }.let { index ->
        if (index < 0) -1 else positions[index]
    }

    private val attributes: Array<VertexFormatElement>
    private val encodings: Array<PackedAttribute?>
    private val attributeOffsets: IntArray
    private val gaps: IntArray
    val attributeCount get() = attributes.size

    init {
        require(nextOffset >= 0) { "Negative vertex stride: $nextOffset" }
        for (index in elements.indices) {
            val element = elements[index]
            val offset = positions[index]
            val size = element.type.size.toLong() * element.count
            require(offset >= 0 && size > 0 && size <= nextOffset.toLong() - offset) {
                "Element ${element.name} at $offset ($size bytes) exceeds vertex stride $nextOffset"
            }
        }

        val attributeIndices = elements.indices.filter { elements[it].usage != VertexUsage.PADDING }
        attributes = Array(attributeIndices.size) { elements[attributeIndices[it]] }
        encodings = Array(attributes.size) { index -> PackedAttribute.entries.firstOrNull { it.matches(attributes[index]) } }
        attributeOffsets = IntArray(attributeIndices.size) { positions[attributeIndices[it]] }
        gaps = buildList {
            var end = 0
            for (index in attributeIndices.sortedBy { positions[it] }) {
                val offset = positions[index]
                if (offset > end) {
                    add(end)
                    add(offset)
                }
                end = maxOf(end, offset + elements[index].size)
            }
            if (end < nextOffset) {
                add(end)
                add(nextOffset)
            }
        }.toIntArray()
    }

    fun attribute(index: Int): VertexFormatElement = attributes[index]

    fun expects(index: Int, encoding: PackedAttribute): Boolean = encodings[index] == encoding

    fun attributeOffset(index: Int): Int = attributeOffsets[index]

    /** Visit the half-open byte ranges not supplied by any attribute, including explicit padding. */
    inline fun forEachGap(fill: (start: Int, end: Int) -> Unit) {
        var index = 0
        while (index < gaps.size) {
            fill(gaps[index], gaps[index + 1])
            index += 2
        }
    }

    override fun contains(vertexFormatElement: VertexFormatElement): Boolean = elements.any { element ->
        element === vertexFormatElement || element.name == vertexFormatElement.name && element.usage == vertexFormatElement.usage &&
                element.index == vertexFormatElement.index && element.type == vertexFormatElement.type && element.count == vertexFormatElement.count
    }

    override fun getElement(index: Int): VertexFormatElement = elements[index]

    override fun getOffset(index: Int): Int = positions[index]

    override fun getElementOffset(usage: VertexUsage): Int {
        for (index in elements.indices) {
            if (elements[index].usage == usage) return positions[index]
        }
        throw IllegalArgumentException("VertexUsage $usage not found in format")
    }

    override fun add(vertexFormatElement: VertexFormatElement) {
        throw UnsupportedOperationException("Packed vertex formats are read-only")
    }

    override fun clear() {
        throw UnsupportedOperationException("Packed vertex formats are read-only")
    }

    companion object {

        fun capture(format: VertexFormat): PackedVertexFormat = when (format) {
            is PackedVertexFormat -> format
            is SimpleVertexFormat -> format.snapshot()
            else -> PackedVertexFormat(format)
        }
    }
}
