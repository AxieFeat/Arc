package arc.font

/**
 * Cluster offsets are UTF-16 code units, with an exclusive clusterEnd.
 */
data class ShapedGlyph(
    val glyphId: Int,
    val clusterStart: Int,
    val clusterEnd: Int,
    val advanceX: Float,
    val advanceY: Float,
    val offsetX: Float,
    val offsetY: Float
)
