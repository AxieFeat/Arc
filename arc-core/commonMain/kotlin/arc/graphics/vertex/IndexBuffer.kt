package arc.graphics.vertex

import arc.graphics.BufferRange
import arc.graphics.BufferUsage

/**
 * The first index is relative to [range]. The vertex bias is measured in vertices.
 */
class IndexBuffer(
    val range: BufferRange,

    /**
     * Encoding of the elements in the slice.
     */
    val type: IndexType,

    /**
     * Number of selected indices.
     */
    val count: Int,

    /**
     * Start relative to the slice in index elements.
     */
    val firstIndex: Int = 0,

    /**
     * Signed bias added to each index.
     */
    val baseVertex: Int = 0
) {

    /**
     * Size of the selected interval in bytes.
     */
    val activeBytes = count.toLong() * type.bytes

    /**
     * Absolute byte offset of the first selected index.
     */
    val offset: Long

    init {
        require(BufferUsage.INDEX in range.buffer.usage) { "Missing INDEX usage" }
        require(range.offset % type.bytes == 0L) { "Misaligned index range" }
        require(firstIndex >= 0 && count >= 0 && firstIndex.toLong() + count <= range.size / type.bytes) {
            "Index range exceeds capacity"
        }
        offset = range.offset + firstIndex.toLong() * type.bytes
    }
}
