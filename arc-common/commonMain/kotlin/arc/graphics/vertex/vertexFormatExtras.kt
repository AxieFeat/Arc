package arc.graphics.vertex

/**
 * Padding contributes to stride and offsets without binding a shader input.
 * A location is the element index in the format.
 *
 * @param bind Callback configuring one vertex attribute.
 */
inline fun VertexFormat.forEachAttribute(bind: (Int, VertexFormatElement, Int) -> Unit) {
    for (index in elements.indices) {
        val element = elements[index]
        if (element.usage == VertexUsage.PADDING) continue

        require(element.count in 1..4) { "Invalid component count for ${element.name}" }
        bind(index, element, getOffset(index))
    }
}
