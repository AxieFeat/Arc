package arc.graphics

import arc.graphics.vertex.IndexBuffer
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import korlibs.math.geom.Matrix4

/**
 * Drawer interface for creating and managing rendering buffers.
 */
interface Drawer {

    /**
     * Create new [DrawBuffer] for rendering.
     *
     * @param mode Mode of render.
     * @param format Format of vertex.
     * @param bufferSize Size for buffer.
     *
     * @return New instance of [DrawBuffer].
     */
    fun begin(mode: DrawerMode, format: VertexFormat, bufferSize: Int = 256): DrawBuffer = DrawBuffer.of(mode, format, bufferSize)

    /**
     * Render buffer.
     *
     * @param buffer Buffer for rendering.
     */
    fun draw(buffer: VertexBuffer)

    /**
     * Render buffer.
     *
     * @param matrix Matrix for transformation (For using it create uniform with the name "modelMatrix").
     * @param buffer Buffer for rendering.
     */
    fun draw(matrix: Matrix4, buffer: VertexBuffer)

    /**
     * Draw the selected index interval with its vertex bias.
     *
     * @param vertices Buffer supplying per-vertex attributes.
     * @param indices Buffer supplying vertex indices.
     */
    fun drawIndexed(vertices: VertexBuffer, indices: IndexBuffer) {
        draw(Mesh(vertices, indices))
    }

    /**
     * Draw one copy of the active vertices per selected instance.
     *
     * @param vertices Buffer supplying per-vertex attributes.
     * @param instances Stream of per-instance attributes.
     * @param count Number of elements in the active range.
     * @param firstInstance First instance record to fetch.
     */
    fun drawInstanced(
        vertices: VertexBuffer,
        instances: InstanceBuffer,
        count: Int = instances.count,
        firstInstance: Int = 0
    ) {
        draw(Mesh(vertices), instances = instances, count = count, firstInstance = firstInstance)
    }

    /**
     * Issue one indexed draw for [count] records starting at [firstInstance].
     *
     * @param vertices Buffer supplying per-vertex attributes.
     * @param indices Buffer supplying vertex indices.
     * @param instances Stream of per-instance attributes.
     * @param count Number of elements in the active range.
     * @param firstInstance First instance record to fetch.
     */
    fun drawIndexedInstanced(
        vertices: VertexBuffer,
        indices: IndexBuffer,
        instances: InstanceBuffer,
        count: Int = instances.count,
        firstInstance: Int = 0
    ) {
        draw(Mesh(vertices, indices), instances = instances, count = count, firstInstance = firstInstance)
    }

    /**
     * Submit indexed records without reading their contents back to the host.
     *
     * @param mesh Geometry supplying vertices and optional indices.
     * @param commands Buffer containing the indexed draw commands.
     * @param instances Stream of per-instance attributes.
     */
    fun drawIndexedIndirect(mesh: Mesh, commands: IndexedCommands, instances: InstanceBuffer? = null) {
        throw UnsupportedOperationException("Indexed indirect drawing is unavailable")
    }

    /**
     * Draw a section of a multi-stream mesh. Empty intervals submit no work.
     *
     * @param mesh Geometry supplying vertices and optional indices.
     * @param section Subset of the mesh to draw.
     * @param instances Stream of per-instance attributes.
     * @param count Number of elements in the active range.
     * @param firstInstance First instance record to fetch.
     */
    fun draw(
        mesh: Mesh,
        section: MeshSection = MeshSection(0, mesh.count),
        instances: InstanceBuffer? = null,
        count: Int = instances?.count ?: 1,
        firstInstance: Int = 0
    ) {
        throw UnsupportedOperationException("Mesh drawing is unavailable")
    }
}
