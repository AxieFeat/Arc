package arc.graphics.vertex

/**
 * Immutable pipeline key. No references to mutable source formats or location maps are retained.
 * @property streams Ordered binding snapshots.
 */
class VertexLayout private constructor(val streams: List<VertexStream>, private val nextLocation: Int) {

    // Automatic bindings start after declared elements, including padding. An explicit location can occupy that suffix.
    private val nextOccupied = firstOccupiedLocation()

    constructor(bindings: List<VertexBinding>) : this(buildList(bindings.size) {
        val used = mutableSetOf<Int>()
        var first = 0
        for (binding in bindings) {
            add(binding.snapshot(first, used))
            first += binding.format.elements.size
        }
    }, bindings.sumOf { it.format.elements.size })

    /**
     * Query the existing automatic base for a dense instance stream without constructing or remapping a binding.
     * Padding in the mesh still consumes a declaration slot. An explicit mesh attribute inside the requested interval
     * prevents that automatic binding; holes elsewhere are not silently substituted. This only tests the additional interval,
     * not the validity of the original mesh, its resources or other device limits.
     *
     * @param attributes Positive number of consecutive non-padding instance attributes.
     * @param limit Exclusive device limit on shader input locations.
     * @return First location, or -1 if the exact interval overlaps a mesh attribute or exceeds the limit.
     * @throws IllegalArgumentException If the count is not positive or the limit is negative.
     */
    fun automaticInstanceLocation(attributes: Int, limit: Int): Int {
        require(attributes > 0 && limit >= 0) { "Invalid attribute count or location limit" }
        return if (attributes <= minOf(nextOccupied, limit) - nextLocation) nextLocation else -1
    }

    /**
     * Append an instance stream while preserving explicit locations and padding in the mesh.
     *
     * @param binding Vertex stream advanced once per instance. Explicit locations must refer to
     * non-padding elements and must not overlap any other attribute in the resulting layout.
     *
     * @return Vertex layout including the additional instance binding.
     */
    fun withInstances(binding: VertexBinding): VertexLayout {
        require(binding.rate == VertexInputRate.INSTANCE) { "Expected an instance binding" }
        val used = mutableSetOf<Int>()
        for (stream in streams) {
            for (attribute in stream.attributes) {
                used.add(attribute.location)
            }
        }
        val extra = binding.snapshot(nextLocation, used)
        return VertexLayout(buildList(streams.size + 1) {
            addAll(streams)
            add(extra)
        }, nextLocation + binding.format.elements.size)
    }

    private fun firstOccupiedLocation(): Int {
        var first = Int.MAX_VALUE
        for (stream in streams) {
            for (attribute in stream.attributes) {
                val location = attribute.location
                if (location >= nextLocation && location < first) first = location
            }
        }
        return first
    }

    override fun equals(other: Any?) = other is VertexLayout && streams == other.streams
    override fun hashCode() = streams.hashCode()
}

private fun VertexBinding.snapshot(first: Int, used: MutableSet<Int>): VertexStream {
    val elements = format.elements
    val stride = format.nextOffset
    require(stride > 0) { "Empty vertex binding" }
    require(locations.keys.all { it in elements.indices && elements[it].usage != VertexUsage.PADDING }) {
        "Only vertex attributes may have an explicit location"
    }
    val attributes = buildList {
        elements.forEachIndexed { index, element ->
            if (element.usage == VertexUsage.PADDING) return@forEachIndexed
            val location = locations[index] ?: (first + index)
            val offset = format.getOffset(index)
            require(location >= 0 && used.add(location)) { "Invalid or duplicate vertex location $location" }
            require(element.count in 1..4 && offset in 0..stride - element.size) { "Invalid attribute at $location" }
            require(offset % element.type.size == 0 && stride % element.type.size == 0) { "Misaligned attribute $location" }
            val end = offset + element.size
            val padded = element.type.size == 1 && element.count == 3 && end < stride &&
                    elements.getOrNull(index + 1)?.usage == VertexUsage.PADDING && format.getOffset(index + 1) == end
            add(VertexAttribute(location, element.type, element.count, offset, padded))
        }
    }
    require(attributes.isNotEmpty()) { "Vertex stream has no attributes" }
    return VertexStream(stride, rate, attributes)
}
