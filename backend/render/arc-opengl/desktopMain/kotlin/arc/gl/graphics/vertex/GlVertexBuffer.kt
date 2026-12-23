package arc.gl.graphics.vertex

import arc.gl.graphics.GlContextResource
import arc.gl.graphics.GlDirectVertices
import arc.gl.graphics.GlRenderContext
import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.defineVertexStore
import arc.graphics.vertex.readOnlySnapshot
import arc.graphics.vertex.requireAttributeLocations
import arc.graphics.vertex.vertexCapacityFor
import arc.graphics.vertex.vertexUploadView
import com.ditchoom.buffer.PlatformBuffer
import org.lwjgl.opengl.GL11.glGetInteger
import org.lwjgl.opengl.GL15.GL_ARRAY_BUFFER
import org.lwjgl.opengl.GL15.GL_ARRAY_BUFFER_BINDING
import org.lwjgl.opengl.GL15.GL_STREAM_DRAW
import org.lwjgl.opengl.GL15.glBindBuffer
import org.lwjgl.opengl.GL15.glBufferData
import org.lwjgl.opengl.GL15.glBufferSubData
import org.lwjgl.opengl.GL15.glDeleteBuffers
import org.lwjgl.opengl.GL20.GL_MAX_VERTEX_ATTRIBS
import java.nio.ByteBuffer

internal class GlVertexBuffer(
    override val mode: DrawerMode,
    format: VertexFormat,
    buffer: PlatformBuffer,
    override var vertices: Int,
    override var size: Int = buffer.remaining(),
) : GlContextResource(), VertexBuffer {

    override val format = format.readOnlySnapshot().also { snapshot ->
        requireCurrentContext()
        snapshot.requireAttributeLocations { glGetInteger(GL_MAX_VERTEX_ATTRIBS) }
        GlDirectVertices.requireStride(snapshot)
    }

    var id: Int = GlDirectVertices.createBuffer().also { check(it != 0) { "Could not create vertex buffer" } }
        private set

    init {
        try {
            write(buffer, vertices)
        } catch (failure: Throwable) {
            try {
                cleanup()
            } catch (cleanupFailure: Throwable) {
                failure.addSuppressed(cleanupFailure)
            }
            throw failure
        }
    }

    override fun bind() {
        requireCurrentContext()
        check(id >= 0) { "Vertex buffer is closed" }
        glBindBuffer(GL_ARRAY_BUFFER, id)
    }

    override fun unbind() {
        requireCurrentContext()
        glBindBuffer(GL_ARRAY_BUFFER, 0)
    }

    override fun write(buffer: PlatformBuffer, vertices: Int) {
        requireCurrentContext()
        check(id >= 0) { "Vertex buffer is closed" }
        val active = buffer.vertexUploadView(vertices, format.nextOffset)
        val capacity = size.vertexCapacityFor(active.remaining())
        if (GlDirectVertices.supported) GlDirectVertices.write(id, active, capacity) else writeBound(active, capacity)
        size = capacity
        this.vertices = vertices
    }

    private fun writeBound(active: ByteBuffer, capacity: Int) {
        val previous = glGetInteger(GL_ARRAY_BUFFER_BINDING)
        try {
            glBindBuffer(GL_ARRAY_BUFFER, id)
            active.defineVertexStore(
                capacity,
                initialize = { glBufferData(GL_ARRAY_BUFFER, it, GL_STREAM_DRAW) },
                reserve = { glBufferData(GL_ARRAY_BUFFER, it, GL_STREAM_DRAW) },
                update = { glBufferSubData(GL_ARRAY_BUFFER, 0, it) },
            )
        } finally {
            glBindBuffer(GL_ARRAY_BUFFER, previous)
        }
    }

    override fun cleanup() {
        if (id >= 0) {
            if (isCurrentContext()) {
                GlRenderContext.invalidate(id)
                glDeleteBuffers(id)
            }
            id = -1
        }
    }

    object Factory : VertexBuffer.Factory {

        override fun create(mode: DrawerMode, format: VertexFormat, buffer: PlatformBuffer, vertices: Int): VertexBuffer {
            return GlVertexBuffer(mode, format, buffer, vertices)
        }
    }
}
