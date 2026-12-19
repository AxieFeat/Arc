package arc.graphics.vertex

/**
 * Resolved input binding.
 * @property stride Byte distance between records.
 * @property rate Input frequency.
 * @property attributes Non-padding elements in declaration order.
 */
data class VertexStream(val stride: Int, val rate: VertexInputRate, val attributes: List<VertexAttribute>)
