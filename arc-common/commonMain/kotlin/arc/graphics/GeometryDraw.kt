package arc.graphics

import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.graphics.vertex.VertexBufferView

/**
 * Resolve all ranges before binding a pipeline, a vertex array or an index buffer.
 */
class GeometryDraw(
    val mesh: Mesh,
    val section: MeshSection,
    val instances: InstanceBuffer?,
    val count: Int,
    val firstInstance: Int,
    val indirect: IndexedCommands? = null
) {

    val layout = if (instances == null) {
        mesh.layout
    } else {
        mesh.layout.withInstances(instances.format)
    }

    val indexOffset get() = mesh.indices?.let { it.offset + section.first.toLong() * it.type.bytes } ?: 0L

    fun validate(device: GraphicsDevice) {
        val limits = device.capabilities.geometry
        require(section.first <= mesh.count - section.count) { "Mesh section exceeds active range" }
        require(layout.streams.size <= limits.maxVertexBindings) { "Vertex binding limit is ${limits.maxVertexBindings}" }
        require(firstInstance == 0 || limits.firstInstance) { "Nonzero firstInstance is unavailable" }

        val indices = mesh.indices
        if (indices != null) {
            require(limits.indexed) { "Index buffers are unavailable" }
            require(indices.baseVertex == 0 || limits.baseVertex) { "Nonzero baseVertex is unavailable" }
            require(mesh.vertices.all { it.vertices > 0 && indices.baseVertex < it.vertices }) {
                "Indexed draw has no addressable vertices"
            }
            require(indices.range.buffer.device === device) { "Foreign index buffer" }
            indices.range.buffer.requireInitialized(indexOffset, section.count.toLong() * indices.type.bytes)
        }

        if (instances != null) {
            require(limits.instancing) { "Instancing is unavailable" }
            instances.checkRange(firstInstance, count)
            require(instances.range.buffer.device === device) { "Foreign instance buffer" }
        } else {
            require(count == 1 && firstInstance == 0) { "Missing instance buffer" }
        }
        checkStreams(device, limits)
    }

    private fun checkStreams(device: GraphicsDevice, limits: GeometryCapabilities) {
        for (index in layout.streams.indices) {
            val buffer = mesh.vertices.getOrNull(index)
            val range = (buffer as? VertexBufferView)?.range ?: if (buffer == null) instances?.range else null
            val stream = layout.validatedStream(index, range?.offset ?: 0L, limits)
            if (buffer != null) {
                require(buffer.format.nextOffset == stream.stride && buffer.resourceGeneration == device.resourceGeneration) {
                    "Invalid stream $index or stale vertex buffer"
                }
                if (buffer is VertexBufferView) buffer.bind()
            }
            if (range != null) {
                require(range.buffer.device === device) { "Foreign vertex stream" }
                val first = if (buffer == null) firstInstance else if (mesh.indices == null) section.first else 0
                val records = if (buffer == null) count else if (mesh.indices == null) section.count else buffer.vertices
                range.buffer.requireInitialized(range.offset + first.toLong() * stream.stride, records.toLong() * stream.stride)
            }
        }
    }
}
