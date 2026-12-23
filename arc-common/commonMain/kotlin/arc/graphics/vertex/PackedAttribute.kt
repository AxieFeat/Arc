package arc.graphics.vertex

/** Physical encodings written by the convenience setters. Debug names do not affect the encoding. */
internal enum class PackedAttribute(
    private val usage: VertexUsage,
    private val type: VertexType,
    private val components: Int,
    private val index: Int = 0
) {

    POSITION(VertexUsage.POSITION, VertexType.FLOAT, 3),
    COLOR(VertexUsage.COLOR, VertexType.UBYTE, 4),
    UV(VertexUsage.UV, VertexType.FLOAT, 2),
    OVERLAY(VertexUsage.UV, VertexType.SHORT, 2, index = 1),
    NORMAL(VertexUsage.NORMAL, VertexType.BYTE, 3);

    fun matches(element: VertexFormatElement): Boolean =
        usage == element.usage && type == element.type && components == element.count && index == element.index
}
