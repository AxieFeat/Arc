package arc.graphics

import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexUsage
import com.ditchoom.buffer.PlatformBuffer

/**
 * Maintains the write cursor and validates the layout before exposing bytes to a device.
 */
internal abstract class PackedVertexWriter(
    final override val mode: DrawerMode,
    final override val format: VertexFormat,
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

    private var closed = false
    private var vertexFormatIndex = 0 // Current index of an element in format.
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

    protected fun beginVertex() {
        checkOpen()
        if (vertexFormatIndex != 0) endVertex()

        // A previous upload limited the readable range to the completed vertices.
        if (readyForRead) {
            storage.setLimit(storage.capacity)
            readyForRead = false
        }
    }

    protected fun checkOpen() {
        check(!closed) { "Draw buffer is closed" }
    }

    protected fun beginElement(element: VertexFormatElement): Int {
        checkOpen()
        check(vertexFormatIndex < format.count) {
            "Can not begin element: ${element.name}, all elements already configured!"
        }
        val expected = format.getElement(vertexFormatIndex)
        check(expected == element) {
            "Can not begin element, waited ${expected.name}, but receive ${element.name}!"
        }

        val offset = checkedOffset(element.size)
        vertexFormatIndex++

        // Padding is part of the uploaded range. Never expose uninitialized native memory.
        while (vertexFormatIndex < format.count) {
            val next = format.getElement(vertexFormatIndex)
            if (next.usage != VertexUsage.PADDING) break

            val padding = checkedOffset(next.size)
            repeat(next.size) { putByte(padding + it, 0) }
            vertexFormatIndex++
        }

        return offset
    }

    private fun checkedOffset(size: Int): Int {
        val offset = vertexCount.toLong() * format.nextOffset + format.getOffset(vertexFormatIndex)
        if (offset < 0 || size < 0 || offset + size > storage.capacity) {
            throw PackedDrawBuffer.DrawBufferOverflowException(
                "DrawBuffer overflow! Required ${offset + size} bytes, but capacity is only ${storage.capacity} bytes."
            )
        }

        return offset.toInt()
    }

    private fun endWriting() {
        checkOpen()
        if (vertexFormatIndex != 0) endVertex()

        storage.position(0)
        storage.setLimit(activeBytes)
        readyForRead = true
    }

    private fun endVertex() {
        require(vertexFormatIndex == format.count) {
            val missing = format.elements.drop(vertexFormatIndex).joinToString(", ") { it.name }
            "Can not build vertex! Missing element in vertex: $missing!"
        }

        vertexCount++
        vertexFormatIndex = 0
    }

    override fun clear() {
        checkOpen()
        storage.position(0)
        storage.setLimit(storage.capacity)

        readyForRead = false
        vertexCount = 0
        vertexFormatIndex = 0
    }

    protected open fun putFloat(offset: Int, value: Float) {
        storage[offset] = value
    }

    protected open fun putInt(offset: Int, value: Int) {
        storage[offset] = value
    }

    protected open fun putByte(offset: Int, value: Byte) {
        storage[offset] = value
    }
}
