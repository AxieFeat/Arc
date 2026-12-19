package arc.graphics.vertex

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
