package arc.graphics

/**
 * A borrowed slice. Closing a view never transfers ownership of its backing storage.
 * @property buffer Backing allocation.
 * @property offset Byte offset of the slice.
 * @property size Capacity of the slice in bytes.
 */
data class BufferRange(val buffer: GraphicsBuffer, val offset: Long = 0, val size: Long = buffer.size - offset) {

    init {
        require(offset >= 0 && size >= 0 && offset <= buffer.size - size) { "Buffer range exceeds ${buffer.size} bytes" }
    }
}
