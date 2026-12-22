package arc.renderer

import arc.graphics.GeometryCapabilities
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexLayout

/** Check only the additional, dense transform/color stream. Normal mesh and resource validation still runs at submission. */
internal fun VertexLayout.batchLocation(format: VertexFormat, limits: GeometryCapabilities, count: Int, strideAlignment: Int = 1): Int {
    if (streams.size >= limits.maxVertexBindings) return -1
    val stride = format.nextOffset
    val attributes = format.elements.size
    if (stride <= 0 || stride > limits.maxVertexStride) return -1
    if (strideAlignment < 1 || stride % strideAlignment != 0) return -1
    if (attributes !in 1..limits.maxVertexAttributes) return -1
    if (format.getOffset(attributes - 1) > limits.maxAttributeOffset) return -1
    if (count.toLong() * stride > minOf(limits.maxBufferSize, Int.MAX_VALUE.toLong())) return -1
    return automaticInstanceLocation(attributes, limits.maxVertexAttributes)
}
