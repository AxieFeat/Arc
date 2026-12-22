package arc.vk.shader

import com.ditchoom.buffer.DirectJvmBuffer
import com.ditchoom.buffer.PlatformBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Keeps an unfinished user write separate from the bytes used by recorded draws. */
internal class UniformWriteStaging {

    private var scratch: ByteBuffer? = null
    var writing = false
        private set

    fun checkIdle() {
        check(!writing) { "Cannot update a uniform buffer from inside its writer" }
    }

    fun write(target: ByteBuffer, offset: Int, size: Int, writer: PlatformBuffer.() -> Unit): Int {
        checkIdle()
        require(size in 0..target.capacity() && offset in 0..target.capacity() - size) { "Uniform update exceeds capacity" }

        val view = staging(size, target.capacity()).slice(0, size).order(ByteOrder.nativeOrder())
        // Writers may read or skip existing fields before advancing the cursor.
        view.put(0, target, offset, size)
        writing = true
        try {
            writer(DirectJvmBuffer(view))
        } finally {
            writing = false
        }

        val written = view.position()
        if (written > 0) target.put(offset, view, 0, written)
        return written
    }

    private fun staging(required: Int, maximum: Int): ByteBuffer {
        val previous = scratch
        if (previous != null && previous.capacity() >= required) return previous
        val grown = minOf(maximum.toLong(), (previous?.capacity() ?: 0) * 2L).toInt()
        // The JVM owns this scratch memory. A borrowed view cannot point into freed canonical CPU storage.
        return ByteBuffer.allocateDirect(maxOf(required, grown)).also { scratch = it }
    }
}
