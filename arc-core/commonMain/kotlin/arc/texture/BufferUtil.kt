package arc.texture

import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.Default
import com.ditchoom.buffer.PlatformBuffer

internal object BufferUtil {

    inline fun <T> ByteArray.withDirectBuffer(block: (PlatformBuffer) -> T): T {
        val buffer = BufferFactory.Default.allocate(size)
        try {
            buffer.writeBytes(this)
            buffer.resetForRead()
            return block(buffer)
        } finally {
            buffer.freeNativeMemory()
        }
    }
}
