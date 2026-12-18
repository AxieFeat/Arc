package arc.gl.graphics

import arc.graphics.Attachment
import arc.gl.graphics.vertex.GlVertexArrayBuffer
import arc.gl.graphics.vertex.GlVertexBuffer
import arc.graphics.DrawerMode
import arc.graphics.GeometryCapabilities
import arc.graphics.GeometryDraw
import arc.graphics.ImmediateGraphicsDevice
import arc.graphics.ImmediateTransfers
import arc.graphics.MemoryUsage
import arc.graphics.SamplerDescription
import arc.graphics.TextureSampling
import arc.graphics.TransferCommands
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.VertexAttribute
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexType
import org.lwjgl.opengl.GL33C as GL
import java.nio.ByteBuffer

internal class GlGraphicsDevice : ImmediateGraphicsDevice(GlRenderContext) {

    override val transfers = ImmediateTransfers(GlTransfers, GL.GL_COPY_READ_BUFFER, GL.GL_COPY_WRITE_BUFFER)

    override fun allocateTexture(width: Int, height: Int, rgba: ByteArray) =
        GlRgbaTexture(width, height, rgba)

    override fun createSampler(description: SamplerDescription): GlTextureSampler {
        checkCurrent()
        return GlTextureSampler(description.filtering, description.repeat)
    }

    override fun allocateSampler(sampling: TextureSampling) = GlTextureSampler(sampling)

    override fun allocateTarget(description: Attachment) = GlRenderTarget(description)

    override fun legacyId(buffer: VertexBuffer): Int {
        val id = when (buffer) {
            is GlVertexBuffer -> buffer.id
            is GlVertexArrayBuffer -> buffer.data.id
            else -> error("Foreign vertex buffer")
        }
        check(id > 0) { "Closed vertex buffer" }
        return id
    }

    override fun createArray(index: Int): Int {
        val array = GL.glGenVertexArrays()
        bindArray(array)
        GL.glBindBuffer(GL.GL_ELEMENT_ARRAY_BUFFER, index)
        return array
    }

    override fun bindArray(id: Int) = GL.glBindVertexArray(id)
    override fun deleteArray(id: Int) = GL.glDeleteVertexArrays(id)
    override fun bindStream(id: Int) = GL.glBindBuffer(GL.GL_ARRAY_BUFFER, id)

    override fun attribute(input: VertexAttribute, stride: Int, offset: Long, divisor: Int) {
        val type = when (input.type) {
            VertexType.FLOAT -> GL.GL_FLOAT
            VertexType.BYTE -> GL.GL_BYTE
            VertexType.UBYTE -> GL.GL_UNSIGNED_BYTE
            VertexType.SHORT -> GL.GL_SHORT
            VertexType.USHORT -> GL.GL_UNSIGNED_SHORT
            VertexType.INT -> GL.GL_INT
            VertexType.UINT -> GL.GL_UNSIGNED_INT
        }
        GL.glEnableVertexAttribArray(input.location)
        if (input.integer) {
            GL.glVertexAttribIPointer(input.location, input.count, type, stride, offset)
        } else {
            GL.glVertexAttribPointer(input.location, input.count, type, input.normalized, stride, offset)
        }
        GL.glVertexAttribDivisor(input.location, divisor)
    }

    override fun issue(draw: GeometryDraw) {
        val mode = when (draw.mesh.mode) {
            DrawerMode.TRIANGLES -> GL.GL_TRIANGLES
            DrawerMode.TRIANGLE_STRIP -> GL.GL_TRIANGLE_STRIP
            DrawerMode.TRIANGLE_FAN -> GL.GL_TRIANGLE_FAN
            DrawerMode.LINES -> GL.GL_LINES
            DrawerMode.LINE_STRIP -> GL.GL_LINE_STRIP
        }
        val indices = draw.mesh.indices
        val size = draw.section.count
        if (indices == null) {
            if (draw.instances == null) GL.glDrawArrays(mode, draw.section.first, size)
            else GL.glDrawArraysInstanced(mode, draw.section.first, size, draw.count)
        } else {
            val type = if (indices.type == IndexType.UINT16) GL.GL_UNSIGNED_SHORT else GL.GL_UNSIGNED_INT
            if (indices.baseVertex != 0) {
                GL.glDrawElementsInstancedBaseVertex(mode, size, type, draw.indexOffset, draw.count, indices.baseVertex)
            } else if (draw.instances == null) {
                GL.glDrawElements(mode, size, type, draw.indexOffset)
            } else {
                GL.glDrawElementsInstanced(mode, size, type, draw.indexOffset, draw.count)
            }
        }
    }

    override fun createStorage() = GL.glGenBuffers()
    override fun deleteStorage(id: Int) = GL.glDeleteBuffers(id)

    override fun fence() = GL.glFenceSync(GL.GL_SYNC_GPU_COMMANDS_COMPLETE, 0).also { check(it != 0L) }
    override fun deleteFence(fence: Long) = GL.glDeleteSync(fence)

    override fun await(fence: Long, block: Boolean): Boolean {
        val result = GL.glClientWaitSync(fence, GL.GL_SYNC_FLUSH_COMMANDS_BIT, if (block) -1L else 0L)
        check(result != GL.GL_WAIT_FAILED) { "Failed to wait for buffer copy" }
        return result != GL.GL_TIMEOUT_EXPIRED
    }

    companion object {

        fun limits(): GeometryCapabilities {
            if (!org.lwjgl.opengl.GL.getCapabilities().OpenGL33) return GeometryCapabilities()
            return ImmediateGraphicsDevice.limits(GL.glGetInteger(GL.GL_MAX_VERTEX_ATTRIBS), baseVertex = true)
        }
    }
}

private object GlTransfers : TransferCommands {

    override fun binding(target: Int) = GL.glGetInteger(target)
    override fun bind(target: Int, id: Int) = GL.glBindBuffer(target, id)

    override fun reserve(size: Long, memory: MemoryUsage) {
        val hint = when (memory) {
            MemoryUsage.STATIC -> GL.GL_STATIC_DRAW
            MemoryUsage.DYNAMIC -> GL.GL_DYNAMIC_DRAW
            MemoryUsage.STREAM -> GL.GL_STREAM_DRAW
            MemoryUsage.READBACK -> GL.GL_STREAM_READ
        }
        GL.glBufferData(GL.GL_COPY_WRITE_BUFFER, size, hint)
    }

    override fun update(offset: Long, data: ByteBuffer, orphan: Boolean) {
        if (orphan) GL.glBufferData(GL.GL_COPY_WRITE_BUFFER, data, GL.GL_STREAM_DRAW)
        else GL.glBufferSubData(GL.GL_COPY_WRITE_BUFFER, offset, data)
    }

    override fun transfer(from: Long, to: Long, bytes: Long) =
        GL.glCopyBufferSubData(GL.GL_COPY_READ_BUFFER, GL.GL_COPY_WRITE_BUFFER, from, to, bytes)

    override fun map(offset: Long, bytes: Long): ByteBuffer? =
        GL.glMapBufferRange(GL.GL_COPY_READ_BUFFER, offset, bytes, GL.GL_MAP_READ_BIT)

    override fun unmap() = GL.glUnmapBuffer(GL.GL_COPY_READ_BUFFER)
}
