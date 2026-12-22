package arc.gles.graphics

import arc.graphics.MemoryUsage
import arc.graphics.checkedReadbackLength
import arc.graphics.copyReadbackAddress
import arc.graphics.queryTransferBinding
import arc.graphics.TransferCommands
import org.lwjgl.opengles.GLES30 as GL
import java.nio.ByteBuffer

internal object GlesTransfers : TransferCommands {

    override fun binding(target: Int) = queryTransferBinding { GL.nglGetIntegerv(target, it) }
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

    override fun readInto(offset: Long, destination: ByteArray, destinationOffset: Int, bytes: Int) {
        val length = checkedReadbackLength(offset, bytes)
        copyReadbackAddress(
            destination, destinationOffset, bytes,
            map = { GL.nglMapBufferRange(GL.GL_COPY_READ_BUFFER, offset, length, GL.GL_MAP_READ_BIT) },
            unmap = ::unmap
        )
    }

    override fun map(offset: Long, bytes: Long): ByteBuffer? =
        GL.glMapBufferRange(GL.GL_COPY_READ_BUFFER, offset, bytes, GL.GL_MAP_READ_BIT)

    override fun unmap() = GL.glUnmapBuffer(GL.GL_COPY_READ_BUFFER)
}
