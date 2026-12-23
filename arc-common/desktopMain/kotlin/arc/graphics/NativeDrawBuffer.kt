package arc.graphics

import arc.graphics.vertex.PackedVertexFormat
import arc.graphics.vertex.VertexFormat
import com.ditchoom.buffer.DirectJvmBuffer
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class NativeDrawBuffer private constructor(
    mode: DrawerMode,
    format: PackedVertexFormat,
    bufferSize: Int,
    private val nativeBuffer: ByteBuffer,
) : PackedDrawBuffer(mode, format, bufferSize, DirectJvmBuffer(nativeBuffer)) {

    private var baseAddress: Long = MemoryUtil.memAddress(nativeBuffer)

    override fun release() {
        MemoryUtil.memFree(nativeBuffer)
        baseAddress = 0
    }

    override fun putFloat(offset: Int, value: Float) {
        MemoryUtil.memPutFloat(baseAddress + offset, value)
    }

    override fun putInt(offset: Int, value: Int) {
        MemoryUtil.memPutInt(baseAddress + offset, value)
    }

    override fun putShort(offset: Int, value: Short) {
        MemoryUtil.memPutShort(baseAddress + offset, value)
    }

    override fun putByte(offset: Int, value: Byte) {
        MemoryUtil.memPutByte(baseAddress + offset, value)
    }

    object Factory : DrawBuffer.Factory {

        override fun create(mode: DrawerMode, format: VertexFormat, bufferSize: Int): DrawBuffer {
            if (ByteOrder.nativeOrder() != ByteOrder.LITTLE_ENDIAN) {
                return PackedDrawBuffer.Factory.create(mode, format, bufferSize)
            }

            val layout = PackedVertexFormat.capture(format)
            val nativeBuffer = MemoryUtil.memAlloc(PackedDrawBuffer.byteCapacity(bufferSize))
            try {
                return NativeDrawBuffer(mode, layout, bufferSize, nativeBuffer)
            } catch (failure: Throwable) {
                MemoryUtil.memFree(nativeBuffer)
                throw failure
            }
        }
    }
}
