package arc.graphics

import com.ditchoom.buffer.PlatformBuffer

/**
 * Borrowed byte interval in a graphics allocation. Operations on this view never transfer ownership.
 * All operation offsets are relative to the view, not the backing allocation.
 *
 * @property buffer Backing allocation.
 * @property offset Absolute byte offset of the slice.
 * @property size Capacity of the slice in bytes.
 */
data class BufferRange(val buffer: GraphicsBuffer, val offset: Long = 0, val size: Long = buffer.size - offset) {

    init {
        require(offset >= 0 && size >= 0 && offset <= buffer.size - size) { "Buffer range exceeds ${buffer.size} bytes" }
    }

    /**
     * Borrow a smaller interval without copying its contents. An empty slice at the end is valid.
     *
     * @param offset Start in bytes from the beginning of this view.
     * @param bytes Number of bytes to include, by default all remaining bytes.
     * @return View into the same allocation.
     */
    fun slice(offset: Long, bytes: Long = size - offset): BufferRange =
        BufferRange(buffer, absoluteOffset(offset, bytes), bytes)

    /**
     * Upload bytes without advancing the source position or touching adjacent suballocations.
     *
     * @param data Borrowed source data.
     * @param offset Start in bytes from the beginning of this view.
     * @param bytes Number of bytes to copy from the current input position.
     */
    fun write(data: PlatformBuffer, offset: Long = 0, bytes: Int = data.remaining()) {
        buffer.write(data, absoluteOffset(offset, bytes.toLong()), bytes)
    }

    /**
     * Copy bytes between borrowed intervals. The backing buffers enforce transfer usages,
     * device identity and the prohibition on overlapping copies.
     *
     * @param destination Borrowed destination interval.
     * @param bytes Number of bytes to transfer.
     * @param sourceOffset Start in bytes relative to this view.
     * @param destinationOffset Start in bytes relative to [destination].
     */
    fun copyTo(destination: BufferRange, bytes: Long, sourceOffset: Long = 0, destinationOffset: Long = 0) {
        val source = absoluteOffset(sourceOffset, bytes)
        val target = destination.absoluteOffset(destinationOffset, bytes)
        buffer.copyTo(destination.buffer, bytes, source, target)
    }

    /**
     * Read initialized bytes from a readback allocation. A length that cannot be represented
     * by one byte array must be split into smaller explicit reads by the caller.
     *
     * @param offset Start in bytes from the beginning of this view.
     * @param bytes Number of bytes to return, by default all remaining bytes in this view.
     * @return Copy of the requested data.
     */
    fun read(offset: Long = 0, bytes: Int = remainingByteCount(size, offset)): ByteArray =
        buffer.read(absoluteOffset(offset, bytes.toLong()), bytes)

    /**
     * Read initialized bytes relative to this slice into caller-owned [destination].
     * The destination range must fit and cannot extend the read past the end of this view.
     *
     * @param destination Borrowed output array; bytes outside the selected interval stay unchanged.
     * @param sourceOffset First source byte relative to this view.
     * @param destinationOffset First output byte to replace.
     * @param bytes Number of bytes to copy, by default the remaining destination space.
     */
    fun readInto(destination: ByteArray, sourceOffset: Long = 0, destinationOffset: Int = 0, bytes: Int = destination.size - destinationOffset) {
        buffer.readInto(destination, absoluteOffset(sourceOffset, bytes.toLong()), destinationOffset, bytes)
    }

    private fun absoluteOffset(relative: Long, bytes: Long): Long {
        require(relative >= 0 && bytes >= 0 && relative <= size - bytes) {
            "Invalid relative offset $relative or length $bytes for $size bytes"
        }
        // Construction and the check above guarantee the sum does not exceed buffer.size.
        return offset + relative
    }
}

internal fun remainingByteCount(size: Long, offset: Long): Int {
    require(offset in 0..size) { "Invalid read offset $offset for $size bytes" }
    val remaining = size - offset
    require(remaining <= Int.MAX_VALUE) { "Read range exceeds a single byte array: $remaining bytes" }
    return remaining.toInt()
}
