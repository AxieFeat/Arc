package arc.gl.graphics.vertex

import arc.gl.graphics.GlContextResource
import arc.gl.graphics.GlRenderContext
import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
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
import org.lwjgl.opengl.GL15.glGenBuffers
import org.lwjgl.opengl.GL20.GL_MAX_VERTEX_ATTRIBS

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
    }

    var id: Int = glGenBuffers().also { check(it != 0) { "Could not create vertex buffer" } }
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
        val previous = glGetInteger(GL_ARRAY_BUFFER_BINDING)
        try {
            glBindBuffer(GL_ARRAY_BUFFER, id)
            // Redefining storage keeps data referenced by in-flight draws intact.
            if (active.hasRemaining() && active.remaining() == capacity) {
                glBufferData(GL_ARRAY_BUFFER, active, GL_STREAM_DRAW)
            } else {
                glBufferData(GL_ARRAY_BUFFER, capacity.toLong(), GL_STREAM_DRAW)
                if (active.hasRemaining()) glBufferSubData(GL_ARRAY_BUFFER, 0, active)
            }
        } finally {
            glBindBuffer(GL_ARRAY_BUFFER, previous)
        }
        size = capacity
        this.vertices = vertices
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
