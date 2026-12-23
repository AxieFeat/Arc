package arc.graphics.vertex

/**
 * Resolved input binding.
 * @property stride Byte distance between records.
 * @property rate Input frequency.
 * @property attributes Non-padding elements in declaration order.
 */
data class VertexStream(val stride: Int, val rate: VertexInputRate, val attributes: List<VertexAttribute>) {

    // Only the owning VertexLayout consumes these bounds, from the immutable attributes it snapshots.
    internal val maxLocation: Int
    internal val maxOffset: Int
    internal val alignmentMask: Long

    init {
        var location = -1
        var offset = 0
        var bytes = 1
        for (attribute in attributes) {
            location = maxOf(location, attribute.location)
            offset = maxOf(offset, attribute.offset)
            bytes = maxOf(bytes, attribute.type.size)
        }
        maxLocation = location
        maxOffset = offset
        // Every native component is 1, 2 or 4 bytes, so satisfying the widest alignment satisfies every attribute.
        alignmentMask = (bytes - 1).toLong()
    }
}
