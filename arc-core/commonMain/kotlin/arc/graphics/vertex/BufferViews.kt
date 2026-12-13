package arc.graphics.vertex

import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.DrawerMode
import arc.util.checkedProduct
import com.ditchoom.buffer.PlatformBuffer

/**
 * Unsigned element encoding.
 * @property bytes Size of one index.
 */
enum class IndexType(val bytes: Int) {

    /**
     * Two bytes per index.
     */
    UINT16(2),

    /**
     * Four bytes per index.
     */
    UINT32(4)
}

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

/**
 * Fixed-capacity adapter. The caller owns [range] and can create several independent views.
 */
class VertexBufferView(
    val range: BufferRange,
    override val format: VertexFormat,
    override val mode: DrawerMode = DrawerMode.TRIANGLES,
    vertices: Int = 0
) : VertexArrayBuffer {

    private val stride = format.nextOffset
    private var closed = false

    override val resourceGeneration = range.buffer.resourceGeneration
    override val size = range.size.toInt()
    override var vertices = vertices
        private set

    init {
        require(BufferUsage.VERTEX in range.buffer.usage) { "Missing VERTEX usage" }
        require(range.size <= Int.MAX_VALUE && stride > 0 && vertices in 0..size / stride) { "Invalid vertex range" }
    }

    override fun write(buffer: PlatformBuffer, vertices: Int) {
        bind()
        require(vertices in 0..size / stride) { "Vertex count exceeds capacity" }
        range.buffer.write(buffer, range.offset, checkedProduct(vertices, stride))
        this.vertices = vertices
    }

    override fun bind() {
        check(!closed && stride == format.nextOffset) { "Closed view or modified vertex format" }
    }

    override fun unbind() = Unit

    override fun cleanup() {
        closed = true
    }
}
