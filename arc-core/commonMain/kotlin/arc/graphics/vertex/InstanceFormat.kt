package arc.graphics.vertex

/**
 * Standard instance records in column-major order.
 */
object InstanceFormat {

    /**
     * Four floating-point columns.
     */
    val TRANSFORM get() = transform(false)

    /**
     * A transform followed by normalized RGBA8.
     */
    val TRANSFORM_COLOR get() = transform(true)

    private fun transform(color: Boolean): VertexFormat {
        val builder = VertexFormat.builder()
        repeat(4) { builder.add(VertexFormatElement.of("Column$it", it, VertexType.FLOAT, VertexUsage.GENERIC, 4)) }
        if (color) builder.add(VertexFormatElement.COLOR)
        return builder.build()
    }
}
