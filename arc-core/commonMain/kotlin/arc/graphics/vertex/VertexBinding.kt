package arc.graphics.vertex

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
