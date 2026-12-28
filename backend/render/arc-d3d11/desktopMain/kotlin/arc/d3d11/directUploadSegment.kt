package arc.d3d11

import java.lang.foreign.MemorySegment
import java.nio.ByteBuffer

/** Borrow the exact direct buffer capacity used by the existing JNI contract, including bounded slices. */
internal fun directUploadSegment(data: ByteBuffer): MemorySegment {
    check(data.isDirect && data.capacity() > 0) { "Expected direct buffer" }
    val view = if (data.position() == 0 && data.limit() == data.capacity()) data else data.duplicate().clear()
    return MemorySegment.ofBuffer(view)
}
