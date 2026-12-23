package arc.vk.shader

import com.ditchoom.buffer.DirectJvmBuffer
import com.ditchoom.buffer.PlatformBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Compares committed byte ranges and keeps unfinished writers separate from recorded draws. */
internal class UniformWriteStaging(private val target: ByteBuffer) {

    private val current = target.duplicate()
    private var scratch: ByteBuffer? = null
    var first = target.capacity()
        private set
    var end = 0
        private set
    val dirty get() = first < end
    var writing = false
        private set

    fun markPublished() {
        first = target.capacity()
        end = 0
    }

    fun checkIdle() {
        check(!writing) { "Cannot update a uniform buffer from inside its writer" }
    }

    fun copy(source: ByteBuffer): Int {
        checkIdle()
        require(source.remaining() <= target.capacity()) { "Uniform update exceeds capacity" }
        return commit(0, source)
    }

    fun write(offset: Int, size: Int, writer: PlatformBuffer.() -> Unit): Int {
        checkIdle()
        require(size in 0..target.capacity() && offset in 0..target.capacity() - size) { "Uniform update exceeds capacity" }

        val storage = staging(size, target.capacity())
        val view = storage.slice(0, size).order(ByteOrder.nativeOrder())
        // Writers may read or skip existing fields before advancing the cursor.
        view.put(0, target, offset, size)
        writing = true
        try {
            writer(DirectJvmBuffer(view))
        } finally {
            writing = false
        }

        // The user received a slice, not this private source window. Do not disturb their cursor or limit.
        storage.limit(view.position())
        try {
            return commit(offset, storage)
        } finally {
            storage.clear()
        }
    }

    /** Zero means no bytes changed; otherwise return the advanced prefix length for dirty-range tracking. */
    private fun commit(offset: Int, source: ByteBuffer): Int {
        val bytes = source.remaining()
        if (bytes == 0) return 0
        current.limit(offset + bytes).position(offset)
        val difference = current.mismatch(source)
        if (difference < 0) return 0
        // No need to recopy the prefix already found identical, even for large or mostly unchanged blocks.
        val start = offset + difference
        target.put(start, source, source.position() + difference, bytes - difference)
        first = minOf(first, start)
        end = maxOf(end, offset + bytes)
        return bytes
    }

    private fun staging(required: Int, maximum: Int): ByteBuffer {
        val previous = scratch
        if (previous != null && previous.capacity() >= required) return previous
        val grown = minOf(maximum.toLong(), (previous?.capacity() ?: 0) * 2L).toInt()
        // The JVM owns this scratch memory. A borrowed view cannot point into freed canonical CPU storage.
        return ByteBuffer.allocateDirect(maxOf(required, grown)).also { scratch = it }
    }
}
