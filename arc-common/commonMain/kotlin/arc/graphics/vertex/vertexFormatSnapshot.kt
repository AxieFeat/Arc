package arc.graphics.vertex

/**
 * Returns a read-only copy of this layout, including attribute values, offsets and stride.
 * Later edits to the source do not change the result. Unchanged built-in formats may share a
 * snapshot; custom element implementations are copied on every capture. Do not edit the source
 * concurrently with this call.
 *
 * @return Stable format for a writer, upload or stored vertex layout.
 * @throws IllegalArgumentException If a declared element does not fit its stride.
 */
fun VertexFormat.readOnlySnapshot(): VertexFormat = when {
    this is PackedVertexFormat -> this
    this is SimpleVertexFormat && elements.all { it is SimpleVertexFormatElement } -> snapshot()
    else -> PackedVertexFormat(this)
}
