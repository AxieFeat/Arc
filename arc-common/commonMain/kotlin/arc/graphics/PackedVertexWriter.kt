package arc.graphics

import arc.graphics.vertex.PackedAttribute
import arc.graphics.vertex.PackedVertexFormat
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import com.ditchoom.buffer.PlatformBuffer

/**
 * Maintains the write cursor and validates the layout before exposing bytes to a device.
 */
internal abstract class PackedVertexWriter(
    final override val mode: DrawerMode,
    final override val format: PackedVertexFormat,
    final override val bufferSize: Int,
    private val storage: PlatformBuffer
) : DrawBuffer {

    final override val byteBuffer: PlatformBuffer
        get() {
            checkOpen()
            return storage
        }

    final override var vertexCount = 0
        private set

    final override var activeBytes = 0
        private set

    private var closed = false
    private var attributeIndex = 0
    private var readyForRead = false

    override fun finish(): PlatformBuffer {
        endWriting()
        return byteBuffer
    }

    override fun build(): VertexBuffer {
        endWriting()

        return VertexBuffer.of(mode, format, byteBuffer, vertexCount)
    }

    override fun buildArray(): VertexArrayBuffer {
        endWriting()

        return VertexArrayBuffer.of(mode, format, byteBuffer, vertexCount)
    }

    final override fun cleanup() {
        if (closed) return
        closed = true
        release()
    }

    protected open fun release() {
        storage.freeNativeMemory()
    }

    protected fun checkOpen() {
        check(!closed) { "Draw buffer is closed" }
    }

    protected fun beginElement(element: PackedAttribute, startsVertex: Boolean = false): Int {
        checkOpen()
        if (startsVertex && attributeIndex != 0) endVertex()

        check(attributeIndex < format.attributeCount) {
            "Can not begin element: ${element.name}, all elements already configured!"
        }
        check(format.expects(attributeIndex, element)) {
            "Can not begin element, waited ${format.attribute(attributeIndex).name}, but receive ${element.name}!"
        }
        if (attributeIndex == 0) reserveVertex()
        return activeBytes + format.attributeOffset(attributeIndex++)
    }

    private fun reserveVertex() {
        val stride = format.nextOffset
        if (stride > storage.capacity - activeBytes) {
            throw PackedDrawBuffer.DrawBufferOverflowException(
                "DrawBuffer overflow! Required ${activeBytes.toLong() + stride} bytes, but capacity is only ${storage.capacity} bytes."
            )
        }
        if (readyForRead) {
            storage.setLimit(storage.capacity)
            readyForRead = false
        }

        // Neither the allocator nor a previous use of this storage guarantees that holes contain zeros.
        format.forEachGap { start, end ->
            for (offset in (activeBytes + start) until (activeBytes + end)) {
                putByte(offset, 0)
            }
        }
    }

    private fun endWriting() {
        checkOpen()
        if (attributeIndex != 0) endVertex()

        storage.position(0)
        storage.setLimit(activeBytes)
        readyForRead = true
    }

    private fun endVertex() {
        require(attributeIndex == format.attributeCount) {
            val missing = (attributeIndex until format.attributeCount).joinToString(", ") { format.attribute(it).name }
            "Can not build vertex! Missing element in vertex: $missing!"
        }

        vertexCount++
        activeBytes += format.nextOffset
        attributeIndex = 0
    }

    override fun clear() {
        checkOpen()
        storage.position(0)
        storage.setLimit(storage.capacity)

        readyForRead = false
        vertexCount = 0
        activeBytes = 0
        attributeIndex = 0
    }

    protected open fun putFloat(offset: Int, value: Float) {
        storage[offset] = value
    }

    protected open fun putInt(offset: Int, value: Int) {
        storage[offset] = value
    }

    protected open fun putShort(offset: Int, value: Short) {
        storage[offset] = value
    }

    protected open fun putByte(offset: Int, value: Byte) {
        storage[offset] = value
    }
}
