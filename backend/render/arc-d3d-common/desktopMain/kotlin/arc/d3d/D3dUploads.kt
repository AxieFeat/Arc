package arc.d3d

import java.nio.ByteBuffer

/** Synchronous JNI writes may borrow one scratch allocation on the context's render thread. */
internal class D3dUploads(private val bridge: D3dBridge) {

    private var scratch: ByteBuffer? = null

    fun write(id: Int, offset: Int, source: ByteBuffer, bytes: Int) {
        require(bytes in 1..source.remaining())
        if (source.isDirect) {
            bridge.write(id, offset, source.slice(source.position(), bytes))
            return
        }

        val staging = reserve(bytes)
        staging.clear()
        staging.put(0, source, source.position(), bytes)
        // JNI reads GetDirectBufferCapacity, not limit. Never include bytes from a previous write.
        bridge.write(id, offset, if (staging.capacity() == bytes) staging else staging.slice(0, bytes))
    }

    fun clear() {
        scratch = null
    }

    private fun reserve(bytes: Int): ByteBuffer {
        if (bytes > MAX_CACHED_BYTES) return ByteBuffer.allocateDirect(bytes)
        val current = scratch
        if (current != null && bytes <= current.capacity()) return current
        val capacity = maxOf(1, (bytes - 1).takeHighestOneBit() shl 1)
        return ByteBuffer.allocateDirect(capacity).also { scratch = it }
    }

    private companion object {

        const val MAX_CACHED_BYTES = 1024 * 1024
    }
}
