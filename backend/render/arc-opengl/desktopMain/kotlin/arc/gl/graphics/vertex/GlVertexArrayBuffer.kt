package arc.gl.graphics.vertex

import arc.gl.graphics.GlContextResource
import arc.gl.graphics.GlDirectVertices
import arc.gl.graphics.GlVertexUploader
import arc.graphics.DrawerMode
import arc.graphics.ImmediateVertexArray
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexFormat
import com.ditchoom.buffer.PlatformBuffer
import org.lwjgl.opengl.GL33C as GL

internal class GlVertexArrayBuffer(
    override val mode: DrawerMode,
    format: VertexFormat,
    buffer: PlatformBuffer,
    vertices: Int,
) : GlContextResource(), VertexArrayBuffer {

    private val array = ImmediateVertexArray(Commands, ::isCurrentContext) {
        GlVertexBuffer(mode, format, buffer, vertices)
    }
    val data get() = array.data
    override val format get() = data.format
    override val size get() = data.size
    override val vertices get() = data.vertices

    override fun bind() {
        requireCurrentContext()
        array.bind()
    }

    override fun unbind() {
        requireCurrentContext()
        GL.glBindVertexArray(0)
    }

    override fun write(buffer: PlatformBuffer, vertices: Int) = data.write(buffer, vertices)

    override fun cleanup() {
        array.close()
    }

    private object Commands : ImmediateVertexArray.Commands<GlVertexBuffer> {

        override fun array() = GL.glGetInteger(GL.GL_VERTEX_ARRAY_BINDING)

        override fun buffer() = GL.glGetInteger(GL.GL_ARRAY_BUFFER_BINDING)

        override fun create() = GlDirectVertices.createArray()

        override fun configureNamed(name: Int, data: GlVertexBuffer) = GlDirectVertices.configure(name, data)

        override fun bindArray(name: Int) {
            GL.glBindVertexArray(name)
        }

        override fun bindBuffer(name: Int) {
            GL.glBindBuffer(GL.GL_ARRAY_BUFFER, name)
        }

        override fun attributes(format: VertexFormat) {
            GlVertexUploader.bindAttributes(format)
        }

        override fun delete(name: Int) {
            GL.glDeleteVertexArrays(name)
        }
    }

    object Factory : VertexArrayBuffer.Factory {

        override fun create(mode: DrawerMode, format: VertexFormat, buffer: PlatformBuffer, vertices: Int): VertexArrayBuffer =
            GlVertexArrayBuffer(mode, format, buffer, vertices)
    }
}
