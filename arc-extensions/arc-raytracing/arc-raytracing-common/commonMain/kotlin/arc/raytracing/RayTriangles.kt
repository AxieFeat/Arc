package arc.raytracing

import arc.graphics.DrawerMode
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexType

/**
 * Resolve the same triangle stream, vertex bias and index interval for Vulkan and DXR.
 */
@Suppress("MagicNumber") // Three indices make one triangle in the geometry stream.
class RayTriangles(mesh: Mesh, triangleLimit: Int) {

    val stream = mesh.vertices.first() as VertexBufferView
    val layout = mesh.layout.streams.first()
    val position = layout.attributes.first { it.location == 0 }
    val indices = mesh.indices
    val bias = indices?.baseVertex ?: 0
    val range = stream.range
    val vertexBytes = stream.vertices.toLong() * layout.stride
    val offset = range.offset + position.offset + bias.toLong() * layout.stride

    init {
        require(mesh.rayTracingInput && mesh.mode == DrawerMode.TRIANGLES && mesh.count > 0 && mesh.count % 3 == 0)
        require(mesh.count / 3 <= triangleLimit)
        stream.bind()
        require(position.type == VertexType.FLOAT && position.count >= 3 && layout.stride % 4 == 0)
        require(bias in 0 until stream.vertices && (range.offset + position.offset) % 4 == 0L)
    }
}
