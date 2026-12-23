package arc.graphics

import java.nio.ByteBuffer

interface TransferCommands {

    fun binding(target: Int): Int
    fun bind(target: Int, id: Int)
    fun reserve(size: Long, memory: MemoryUsage)
    fun update(offset: Long, data: ByteBuffer, orphan: Boolean)
    fun transfer(from: Long, to: Long, bytes: Long)
    fun map(offset: Long, bytes: Long): ByteBuffer?
    fun unmap(): Boolean

    /** Fill a borrowed output range; implementations without an address-based reader keep the mapped-view fallback. */
    fun readInto(offset: Long, destination: ByteArray, destinationOffset: Int, bytes: Int) {
        val length = checkedReadbackLength(offset, bytes)
        copyReadbackView(destination, destinationOffset, bytes, { map(offset, length) }) { unmap() }
    }
}
