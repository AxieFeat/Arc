package arc.gl.graphics.vertex

import arc.gl.graphics.GlContextResource
import arc.gl.graphics.GlRenderContext
import arc.gl.graphics.GlVertexUploader
import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexFormat
import com.ditchoom.buffer.PlatformBuffer
import org.lwjgl.opengl.GL30.glBindVertexArray
import org.lwjgl.opengl.GL30.glDeleteVertexArrays
import org.lwjgl.opengl.GL30.glGenVertexArrays

internal class GlVertexArrayBuffer(
    override val mode: DrawerMode,
    override val format: VertexFormat,
    buffer: PlatformBuffer,
    vertices: Int,
) : GlContextResource(), VertexArrayBuffer {

    private val data = GlVertexBuffer(mode, format, buffer, vertices)
    override val size get() = data.size
    override val vertices get() = data.vertices
    private var bindingId = glGenVertexArrays()

    init {
        try {
            GlRenderContext.beginScopedPass(emptySet()).use {
                bind()
                data.bind()
                GlVertexUploader.bindAttributes(format)
            }
        } catch (failure: Throwable) {
            cleanup()
            throw failure
        }
    }

    override fun bind() {
        requireCurrentContext()
        check(bindingId >= 0) { "Vertex array is closed" }
        glBindVertexArray(bindingId)
    }

    override fun unbind() {
        requireCurrentContext()
        glBindVertexArray(0)
    }

    override fun write(buffer: PlatformBuffer, vertices: Int) = data.write(buffer, vertices)

    override fun cleanup() {
        if (bindingId >= 0) {
            if (isCurrentContext()) glDeleteVertexArrays(bindingId)
            bindingId = -1
        }
        data.cleanup()
    }

    object Factory : VertexArrayBuffer.Factory {

        override fun create(mode: DrawerMode, format: VertexFormat, buffer: PlatformBuffer, vertices: Int): VertexArrayBuffer =
            GlVertexArrayBuffer(mode, format, buffer, vertices)
    }
}
