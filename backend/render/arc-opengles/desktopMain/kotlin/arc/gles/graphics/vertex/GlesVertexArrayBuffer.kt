package arc.gles.graphics.vertex

import arc.gles.graphics.GlesContextResource
import arc.gles.graphics.GlesRenderContext
import arc.gles.graphics.GlesVertexUploader
import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexFormat
import com.ditchoom.buffer.PlatformBuffer
import org.lwjgl.opengles.GLES30.glBindVertexArray
import org.lwjgl.opengles.GLES30.glDeleteVertexArrays
import org.lwjgl.opengles.GLES30.glGenVertexArrays

internal class GlesVertexArrayBuffer(
    override val mode: DrawerMode,
    override val format: VertexFormat,
    buffer: PlatformBuffer,
    vertices: Int,
) : GlesContextResource(), VertexArrayBuffer {

    private val data = GlesVertexBuffer(mode, format, buffer, vertices)
    override val size get() = data.size
    override val vertices get() = data.vertices
    private var bindingId = glGenVertexArrays()

    init {
        try {
            GlesRenderContext.beginScopedPass(emptySet()).use {
                bind()
                data.bind()
                GlesVertexUploader.bindAttributes(format)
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
            GlesVertexArrayBuffer(mode, format, buffer, vertices)
    }
}
