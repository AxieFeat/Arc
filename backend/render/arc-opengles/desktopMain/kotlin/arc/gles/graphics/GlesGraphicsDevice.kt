package arc.gles.graphics

import arc.graphics.Attachment
import arc.gles.graphics.vertex.GlesVertexArrayBuffer
import arc.gles.graphics.vertex.GlesVertexBuffer
import arc.graphics.DrawerMode
import arc.graphics.GeometryCapabilities
import arc.graphics.GeometryDraw
import arc.graphics.ImmediateGraphicsDevice
import arc.graphics.ImmediateTransfers
import arc.graphics.SamplerDescription
import arc.graphics.TextureSampling
import arc.graphics.vertex.IndexBuffer
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.VertexAttribute
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexType
import org.lwjgl.opengles.EXTBaseInstance
import org.lwjgl.opengles.GLES.getCapabilities
import org.lwjgl.opengles.GLES30 as GL

internal class GlesGraphicsDevice : ImmediateGraphicsDevice(GlesRenderContext) {

    private val baseVertex = GlesBaseVertex.current()
    override val nativeBaseInstance = getCapabilities().GL_EXT_base_instance
    override val transfers = ImmediateTransfers(GlesTransfers, GL.GL_COPY_READ_BUFFER, GL.GL_COPY_WRITE_BUFFER)

    override fun allocateTexture(width: Int, height: Int, rgba: ByteArray) =
        GlesRgbaTexture(width, height, rgba)

    override fun createSampler(description: SamplerDescription): GlesTextureSampler {
        checkCurrent()
        return GlesTextureSampler(description.filtering, description.repeat)
    }

    override fun allocateSampler(sampling: TextureSampling) = GlesTextureSampler(sampling)

    override fun allocateTarget(description: Attachment) = GlesRenderTarget(description)

    override fun legacyId(buffer: VertexBuffer): Int {
        val id = when (buffer) {
            is GlesVertexBuffer -> buffer.id
            is GlesVertexArrayBuffer -> buffer.data.id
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
        val size = draw.section.count
        val base = if (nativeBaseInstance) draw.firstInstance else 0
        val indices = draw.mesh.indices
        if (indices == null) {
            when {
                base != 0 -> EXTBaseInstance.glDrawArraysInstancedBaseInstanceEXT(mode, draw.section.first, size, draw.count, base)
                draw.instances != null -> GL.glDrawArraysInstanced(mode, draw.section.first, size, draw.count)
                else -> GL.glDrawArrays(mode, draw.section.first, size)
            }
        } else {
            issueIndexed(draw, indices, mode, base)
        }
    }

    private fun issueIndexed(draw: GeometryDraw, indices: IndexBuffer, mode: Int, base: Int) {
        val size = draw.section.count
        val type = if (indices.type == IndexType.UINT16) GL.GL_UNSIGNED_SHORT else GL.GL_UNSIGNED_INT
        val bias = indices.baseVertex
        if (base != 0 && bias != 0) {
            EXTBaseInstance.glDrawElementsInstancedBaseVertexBaseInstanceEXT(mode, size, type, draw.indexOffset, draw.count, bias, base)
            return
        }
        when {
            bias != 0 -> baseVertex.draw(draw, mode, type, bias)
            base != 0 -> EXTBaseInstance.glDrawElementsInstancedBaseInstanceEXT(mode, size, type, draw.indexOffset, draw.count, base)
            draw.instances != null -> GL.glDrawElementsInstanced(mode, size, type, draw.indexOffset, draw.count)
            else -> GL.glDrawElements(mode, size, type, draw.indexOffset)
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
            val capabilities = getCapabilities()
            if (!capabilities.GLES30) return GeometryCapabilities()
            val supported = GlesBaseVertex.current(capabilities) != GlesBaseVertex.NONE
            return ImmediateGraphicsDevice.limits(GL.glGetInteger(GL.GL_MAX_VERTEX_ATTRIBS), baseVertex = supported)
        }
    }
}
