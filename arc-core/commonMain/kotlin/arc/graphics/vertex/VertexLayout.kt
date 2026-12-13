package arc.graphics.vertex

/**
 * Select when a binding advances.
 */
enum class VertexInputRate {

    /**
     * Advance for every vertex.
     */
    VERTEX,

    /**
     * Advance once per instance.
     */
    INSTANCE
}

/**
 * Input stream description.
 * @property format Element sequence to snapshot.
 * @property rate Input frequency.
 * @property locations Optional map from element indices to shader locations.
 */
data class VertexBinding(
    val format: VertexFormat,
    val rate: VertexInputRate = VertexInputRate.VERTEX,
    val locations: Map<Int, Int> = emptyMap()
)

/**
 * Input resolved from a vertex format.
 * @property location Shader attribute index.
 * @property type Component encoding.
 * @property count Number of components.
 * @property offset Byte offset in the record.
 * @property padded True when an adjacent padding byte permits a four-component fetch.
 */
data class VertexAttribute(
    val location: Int,
    val type: VertexType,
    val count: Int,
    val offset: Int,
    val padded: Boolean
) {

    /**
     * Byte formats map to normalized floats.
     */
    val normalized get() = type == VertexType.BYTE || type == VertexType.UBYTE

    /**
     * Integer shader inputs retain their original bit representation.
     */
    val integer get() = type == VertexType.INT || type == VertexType.UINT
}

/**
 * Resolved input binding.
 * @property stride Byte distance between records.
 * @property rate Input frequency.
 * @property attributes Non-padding elements in declaration order.
 */
data class VertexStream(val stride: Int, val rate: VertexInputRate, val attributes: List<VertexAttribute>)

/**
 * Immutable pipeline key. No references to mutable source formats or location maps are retained.
 * @property streams Ordered binding snapshots.
 */
class VertexLayout private constructor(val streams: List<VertexStream>, private val nextLocation: Int) {

    constructor(bindings: List<VertexBinding>) : this(buildList {
        val used = mutableSetOf<Int>()
        var first = 0
        for (binding in bindings) {
            val format = binding.format
            val stride = format.nextOffset
            require(stride > 0) { "Empty vertex binding" }
            require(binding.locations.keys.all { it in format.elements.indices && format.elements[it].usage != VertexUsage.PADDING }) {
                "Only vertex attributes may have an explicit location"
            }
            val attributes = buildList {
                format.elements.forEachIndexed { index, element ->
                    if (element.usage == VertexUsage.PADDING) return@forEachIndexed
                    val location = binding.locations[index] ?: (first + index)
                    val offset = format.getOffset(index)
                    require(location >= 0 && used.add(location)) { "Invalid or duplicate vertex location $location" }
                    require(element.count in 1..4 && offset in 0..stride - element.size) { "Invalid attribute at $location" }
                    require(offset % element.type.size == 0 && stride % element.type.size == 0) { "Misaligned attribute $location" }
                    val padded = element.type.size == 1 && element.count == 3 &&
                            format.elements.getOrNull(index + 1)?.usage == VertexUsage.PADDING
                    add(VertexAttribute(location, element.type, element.count, offset, padded))
                }
            }
            require(attributes.isNotEmpty()) { "Vertex stream has no attributes" }
            add(VertexStream(stride, binding.rate, attributes))
            first += format.elements.size
        }
    }, bindings.sumOf { it.format.elements.size })

    /** Append an instance stream while preserving explicit locations and padding in the mesh. */
    fun withInstances(binding: VertexBinding): VertexLayout {
        require(binding.rate == VertexInputRate.INSTANCE)
        val locations = binding.format.elements.indices.filter { binding.format.elements[it].usage != VertexUsage.PADDING }
            .associateWith { binding.locations[it] ?: nextLocation + it }
        val extra = VertexLayout(listOf(binding.copy(locations = locations))).streams.single()
        require(streams.none { stream -> stream.attributes.any { it.location in locations.values } }) { "Overlapping attributes" }
        return VertexLayout(buildList {
            addAll(streams)
            add(extra)
        }, nextLocation + binding.format.elements.size)
    }

    override fun equals(other: Any?) = other is VertexLayout && streams == other.streams
    override fun hashCode() = streams.hashCode()
}
