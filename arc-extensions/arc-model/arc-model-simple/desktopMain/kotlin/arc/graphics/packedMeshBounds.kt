package arc.graphics

import arc.graphics.vertex.MeshBounds
import arc.graphics.vertex.VertexType
import arc.graphics.vertex.VertexUsage
import korlibs.math.geom.Vector3F

/** Snapshot just the uploaded POSITION triples, including any cube transform and custom writer offset. */
internal fun DrawBuffer.packedMeshBounds(): MeshBounds? {
    val index = format.elements.indexOfFirst { it.usage == VertexUsage.POSITION && it.type == VertexType.FLOAT && it.count == 3 }
    if (index < 0) return null
    val stride = format.nextOffset
    val position = format.getOffset(index)
    if (stride < TRIPLE_BYTES || position !in 0..stride - TRIPLE_BYTES) return null
    val data = finish()
    val count = vertexCount
    if (count <= 0 || count.toLong() * stride > data.remaining()) return null

    var minX = Float.POSITIVE_INFINITY
    var minY = Float.POSITIVE_INFINITY
    var minZ = Float.POSITIVE_INFINITY
    var maxX = Float.NEGATIVE_INFINITY
    var maxY = Float.NEGATIVE_INFINITY
    var maxZ = Float.NEGATIVE_INFINITY
    val start = data.position() + position
    for (vertex in 0 until count) {
        val offset = start + vertex * stride
        val x = data.getFloat(offset)
        val y = data.getFloat(offset + Float.SIZE_BYTES)
        val z = data.getFloat(offset + 2 * Float.SIZE_BYTES)
        if (!x.isFinite() || !y.isFinite() || !z.isFinite()) return null
        minX = minOf(minX, x)
        minY = minOf(minY, y)
        minZ = minOf(minZ, z)
        maxX = maxOf(maxX, x)
        maxY = maxOf(maxY, y)
        maxZ = maxOf(maxZ, z)
    }
    return MeshBounds(Vector3F(minX, minY, minZ), Vector3F(maxX, maxY, maxZ))
}

private const val TRIPLE_BYTES = 3 * Float.SIZE_BYTES
