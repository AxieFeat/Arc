package arc.d3d12

import java.lang.foreign.MemorySegment
import java.nio.ByteBuffer

/**
 * Match JNI direct-buffer capacity, not its current position or limit. Arc passes bounded slices.
 * The borrowed native segment must not outlive the synchronous upload.
 */
internal fun uploadSegment(offset: Int, data: ByteBuffer): MemorySegment {
    check(data.isDirect && data.capacity() > 0) { "Expected direct buffer" }
    check(offset >= 0 && offset <= Int.MAX_VALUE - data.capacity()) { "Invalid D3D12 upload range" }
    val view = if (data.position() == 0 && data.limit() == data.capacity()) data else data.duplicate().clear()

    return MemorySegment.ofBuffer(view)
}
