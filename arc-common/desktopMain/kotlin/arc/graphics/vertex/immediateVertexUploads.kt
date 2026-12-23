package arc.graphics.vertex

import arc.annotations.InternalApi
import arc.buffer.nioView
import com.ditchoom.buffer.PlatformBuffer
import java.nio.ByteBuffer

/** Checks active shader input locations, querying the device only beyond the GL/ES guaranteed minimum. */
@InternalApi
inline fun VertexFormat.requireAttributeLocations(maximum: () -> Int) {
    var last = -1
    forEachAttribute { index, _, _ -> last = index }
    // Both desktop GL 3.3 and GLES 3.0 guarantee at least 16 vertex attributes.
    if (last >= 16) {
        val supported = maximum()
        require(last < supported) { "Vertex attribute location $last exceeds the device limit of $supported locations" }
    }
}

/** Returns exactly the initialized vertex bytes without changing the source position or limit. */
@InternalApi
fun PlatformBuffer.vertexUploadView(vertices: Int, stride: Int): ByteBuffer {
    require(vertices >= 0) { "Vertex count must be nonnegative" }
    val bytes = Math.multiplyExact(vertices, stride)
    val view = nioView()
    require(view.isDirect) { "Vertex upload requires a direct buffer" }
    require(bytes <= view.remaining()) { "Vertex data requires $bytes initialized bytes, only ${view.remaining()} remain" }
    return view.limit(view.position() + bytes)
}

/** Preserves spare GPU capacity or grows geometrically without overflowing the 32-bit byte limit. */
@InternalApi
fun Int.vertexCapacityFor(bytes: Int): Int {
    require(this >= 0) { "Vertex buffer capacity must be nonnegative" }
    return if (bytes <= this) this else maxOf(bytes, (toLong() * 2).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
}

/** Defines fresh storage in one call for a full payload, or reserves spare capacity and initializes just the active prefix. */
@InternalApi
inline fun ByteBuffer.defineVertexStore(
    capacity: Int,
    initialize: (ByteBuffer) -> Unit,
    reserve: (Long) -> Unit,
    update: (ByteBuffer) -> Unit,
) {
    if (hasRemaining() && remaining() == capacity) {
        initialize(this)
    } else {
        reserve(capacity.toLong())
        if (hasRemaining()) update(this)
    }
}
