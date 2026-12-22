package arc.gles.graphics.vertex

import arc.gles.graphics.GlesContextResource
import arc.gles.graphics.GlesVertexUploader
import arc.graphics.DrawerMode
import arc.graphics.ImmediateVertexArray
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.readOnlySnapshot
import com.ditchoom.buffer.PlatformBuffer
import org.lwjgl.opengles.GLES30 as GL

internal class GlesVertexArrayBuffer(
    override val mode: DrawerMode,
    format: VertexFormat,
    buffer: PlatformBuffer,
    vertices: Int,
) : GlesContextResource(), VertexArrayBuffer {

    override val format = format.readOnlySnapshot().also { requireCurrentContext() }
    private val array = ImmediateVertexArray(Commands, ::isCurrentContext) {
        GlesVertexBuffer(mode, this.format, buffer, vertices)
    }
    val data get() = array.data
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

    private object Commands : ImmediateVertexArray.Commands {

        override fun array() = GL.glGetInteger(GL.GL_VERTEX_ARRAY_BINDING)

        override fun buffer() = GL.glGetInteger(GL.GL_ARRAY_BUFFER_BINDING)

        override fun create() = GL.glGenVertexArrays()

        override fun bindArray(name: Int) {
            GL.glBindVertexArray(name)
        }

        override fun bindBuffer(name: Int) {
            GL.glBindBuffer(GL.GL_ARRAY_BUFFER, name)
        }

        override fun attributes(format: VertexFormat) {
            GlesVertexUploader.bindAttributes(format)
        }

        override fun delete(name: Int) {
            GL.glDeleteVertexArrays(name)
        }
    }

    object Factory : VertexArrayBuffer.Factory {

        override fun create(mode: DrawerMode, format: VertexFormat, buffer: PlatformBuffer, vertices: Int): VertexArrayBuffer =
            GlesVertexArrayBuffer(mode, format, buffer, vertices)
    }
}
