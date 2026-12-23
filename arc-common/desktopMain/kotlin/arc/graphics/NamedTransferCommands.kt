package arc.graphics

import java.nio.ByteBuffer

/** Optional direct buffer operations that do not observe or modify the host's copy-target bindings. */
interface NamedTransferCommands {

    /** Replaces storage for a materialized buffer name using a native memory hint. */
    fun reserve(id: Int, size: Long, memory: MemoryUsage)
    /** Writes the remaining bytes at [offset]. A full [orphan] update replaces the entire storage. */
    fun update(id: Int, offset: Long, data: ByteBuffer, orphan: Boolean)
    /** Copies [bytes] between the named source and target at the given byte offsets. */
    fun transfer(source: Int, target: Int, from: Long, to: Long, bytes: Long)
    /** Returns the requested mapped bytes, or null on driver failure. The view is valid until [unmap]. */
    fun map(id: Int, offset: Long, bytes: Long): ByteBuffer?
    /** Unmaps the named buffer and reports whether the mapped contents remained valid. */
    fun unmap(id: Int): Boolean

    /** Fill a borrowed output range; implementations without an address-based reader keep the mapped-view fallback. */
    fun readInto(id: Int, offset: Long, destination: ByteArray, destinationOffset: Int, bytes: Int) {
        val length = checkedReadbackLength(offset, bytes)
        copyReadbackView(destination, destinationOffset, bytes, { map(id, offset, length) }) { unmap(id) }
    }
}
