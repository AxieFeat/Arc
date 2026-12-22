package arc.graphics.vertex

import kotlin.concurrent.Volatile

/**
 * Immutable pipeline key. No references to mutable source formats or location maps are retained.
 * @property streams Ordered binding snapshots.
 */
class VertexLayout private constructor(val streams: List<VertexStream>, private val nextLocation: Int) {

    // Backend pipeline maps request the hash on every draw; streams and attributes are immutable snapshots.
    private val structuralHash = streams.hashCode()

    @Volatile
    private var prepared: Prepared? = null

    constructor(bindings: List<VertexBinding>) : this(buildList(bindings.size) {
        val used = mutableSetOf<Int>()
        var first = 0
        for (binding in bindings) {
            add(binding.snapshot(first, used))
            first += binding.format.elements.size
        }
    }, bindings.sumOf { it.format.elements.size })

    /**
     * Append an automatically located instance stream. This layout retains at most one
     * immutable snapshot/result pair. Mutable formats without a stable snapshot are resolved
     * on every call; no device limits, buffers or draw ranges are cached.
     *
     * @param format Instance attributes to append after the mesh streams.
     * @return Immutable layout containing the additional stream.
     */
    fun withInstances(format: VertexFormat): VertexLayout {
        val snapshot = (format as? VertexFormat.SnapshotSource)?.layoutSnapshot
            ?: return withInstances(VertexBinding(format, VertexInputRate.INSTANCE))
        val previous = prepared
        if (previous != null && previous.format === snapshot) return previous.layout

        val combined = withInstances(VertexBinding(snapshot, VertexInputRate.INSTANCE))
        prepared = Prepared(snapshot, combined)
        return combined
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

    override fun equals(other: Any?) = other is VertexLayout && streams == other.streams
    override fun hashCode() = structuralHash

    private class Prepared(val format: VertexFormat, val layout: VertexLayout)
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
