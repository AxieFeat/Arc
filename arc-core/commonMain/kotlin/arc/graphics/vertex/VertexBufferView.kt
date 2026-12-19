package arc.graphics.vertex

import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.DrawerMode
import arc.util.checkedProduct
import com.ditchoom.buffer.PlatformBuffer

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
