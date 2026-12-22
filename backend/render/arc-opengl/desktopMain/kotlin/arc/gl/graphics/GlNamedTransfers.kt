package arc.gl.graphics

import arc.graphics.MemoryUsage
import arc.graphics.checkedReadbackLength
import arc.graphics.copyReadbackAddress
import arc.graphics.NamedTransferCommands
import org.lwjgl.opengl.GL45C
import java.nio.ByteBuffer

/** Core 4.5 and ARB_direct_state_access export the same unsuffixed buffer functions. */
internal object GlNamedTransfers : NamedTransferCommands {

    override fun reserve(id: Int, size: Long, memory: MemoryUsage) {
        GL45C.glNamedBufferData(id, size, memory.bufferHint())
    }

    override fun update(id: Int, offset: Long, data: ByteBuffer, orphan: Boolean) {
        if (orphan) GL45C.glNamedBufferData(id, data, GL45C.GL_STREAM_DRAW)
        else GL45C.glNamedBufferSubData(id, offset, data)
    }

    override fun transfer(source: Int, target: Int, from: Long, to: Long, bytes: Long) {
        GL45C.glCopyNamedBufferSubData(source, target, from, to, bytes)
    }

    override fun readInto(id: Int, offset: Long, destination: ByteArray, destinationOffset: Int, bytes: Int) {
        val length = checkedReadbackLength(offset, bytes)
        copyReadbackAddress(
            destination, destinationOffset, bytes,
            map = { GL45C.nglMapNamedBufferRange(id, offset, length, GL45C.GL_MAP_READ_BIT) },
            unmap = { unmap(id) }
        )
    }

    override fun map(id: Int, offset: Long, bytes: Long): ByteBuffer? =
        GL45C.glMapNamedBufferRange(id, offset, bytes, GL45C.GL_MAP_READ_BIT)

    override fun unmap(id: Int) = GL45C.glUnmapNamedBuffer(id)
}
