package arc.raytracing

import arc.graphics.DrawerMode
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexType

/**
 * Resolve the same position stream, vertex bias and index interval for Vulkan and DXR.
 * Attribute location zero contains the position, including when it belongs to a later stream.
 */
@Suppress("MagicNumber") // Three indices make one triangle in the geometry stream.
class RayTriangles(mesh: Mesh, triangleLimit: Int) {

    private val binding = mesh.layout.streams.indexOfFirst { stream -> stream.attributes.any { it.location == 0 } }

    init {
        require(mesh.rayTracingInput && mesh.mode == DrawerMode.TRIANGLES && mesh.count > 0 && mesh.count % 3 == 0)
        require(mesh.count / 3 <= triangleLimit)
        require(binding >= 0) { "A ray tracing mesh needs a position attribute at location zero" }
    }

    val stream = requireNotNull(mesh.vertices[binding] as? VertexBufferView) { "The position stream needs a buffer view" }
    val layout = mesh.layout.streams[binding]
    val position = layout.attributes.first { it.location == 0 }
    val indices = mesh.indices
    val bias = indices?.baseVertex ?: 0
    val range = stream.range

    /** Number of position records addressable by the acceleration structure. */
    val vertexCount = if (indices == null) mesh.count else stream.vertices - bias

    /** Active source bytes from the start of the view, including the indexed vertex bias. */
    val vertexBytes = (vertexCount.toLong() + bias) * layout.stride
    val offset = range.offset + position.offset + bias.toLong() * layout.stride

    init {
        stream.bind()
        require(layout.stride == stream.format.nextOffset) { "Position layout does not match the buffer stride" }
        require(position.type == VertexType.FLOAT && position.count >= 3 && layout.stride % 4 == 0)
        require(bias in 0 until stream.vertices && (range.offset + position.offset) % 4 == 0L)
    }
}
