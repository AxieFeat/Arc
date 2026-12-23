package arc.graphics

/**
 * Borrow an array of indexed draw arguments and an optional unsigned draw count.
 * Each record starts with indexCount, instanceCount, firstIndex, baseVertex and firstInstance.
 * All fields occupy four bytes. Only baseVertex is signed. Indices start at the bound range.
 * The producer must keep the referenced geometry and instances within their active intervals.
 */
class IndexedCommands(
    /**
     * Argument buffer with [BufferUsage.INDIRECT].
     */
    val arguments: BufferRange,
    /**
     * Maximum number of records a draw may consume.
     */
    val capacity: Int,
    /**
     * Byte distance between records.
     */
    val stride: Int = BYTES,
    /**
     * Optional count, clamped to [capacity] by the device.
     */
    val count: BufferRange? = null
) {

    /**
     * Size of the addressed interval, excluding trailing padding.
     */
    val bytes = (capacity.toLong() - 1) * stride + BYTES

    init {
        require(capacity > 0 && stride >= BYTES && stride % Int.SIZE_BYTES == 0)
        checkRange(arguments, bytes)
        if (count != null) checkRange(count, Int.SIZE_BYTES.toLong())
    }

    private fun checkRange(range: BufferRange, size: Long) {
        require(BufferUsage.INDIRECT in range.buffer.usage) { "Missing INDIRECT usage" }
        require(range.offset % Int.SIZE_BYTES == 0L && range.size >= size) { "Invalid indirect range" }
    }

    companion object {

        /**
         * Size of a packed indexed draw record.
         */
        const val BYTES = 5 * Int.SIZE_BYTES
    }
}
