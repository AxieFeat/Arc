package arc.graphics

import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexUsage
import arc.util.Color
import arc.util.SimpleColor
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import com.ditchoom.buffer.PlatformBuffer
import korlibs.math.geom.Matrix4

/**
 * Packs vertices into little-endian storage owned by this draw buffer.
 */
internal open class PackedDrawBuffer(
    final override val mode: DrawerMode,
    final override val format: VertexFormat,
    final override val bufferSize: Int,
    private val storage: PlatformBuffer = BufferFactory.Default.allocate(byteCapacity(bufferSize), ByteOrder.LITTLE_ENDIAN),
) : DrawBuffer {

    final override val byteBuffer: PlatformBuffer
        get() {
            check(!closed) { CLOSED_MESSAGE }
            return storage
        }

    final override var vertexCount = 0
        private set

    private var closed = false
    private var vertexFormatIndex = 0 // Current index of an element in format.
    private var readyForRead = false

    private var xOffset = 0.0f
    private var yOffset = 0.0f
    private var zOffset = 0.0f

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

    override fun addVertex(x: Float, y: Float, z: Float): PackedDrawBuffer {
        check(!closed) { CLOSED_MESSAGE }
        if (vertexFormatIndex != 0) endVertex()

        // A previous upload limited the readable range to the completed vertices.
        if (readyForRead) {
            storage.setLimit(storage.capacity)
            readyForRead = false
        }

        val offset = beginElement(VertexFormatElement.POSITION)
        putFloat(offset, x + xOffset)
        putFloat(offset + Float.SIZE_BYTES, y + yOffset)
        putFloat(offset + Float.SIZE_BYTES * 2, z + zOffset)

        return this
    }

    override fun addVertex(matrix: Matrix4, x: Float, y: Float, z: Float): PackedDrawBuffer {
        return addVertex(
            matrix.v00 * x + matrix.v01 * y + matrix.v02 * z + matrix.v03,
            matrix.v10 * x + matrix.v11 * y + matrix.v12 * z + matrix.v13,
            matrix.v20 * x + matrix.v21 * y + matrix.v22 * z + matrix.v23
        )
    }

    override fun setColor(red: Int, green: Int, blue: Int, alpha: Int): PackedDrawBuffer {
        val offset = beginElement(VertexFormatElement.COLOR)
        putInt(
            offset,
            (alpha shl COLOR_ALPHA_SHIFT) or
                    ((blue and BYTE_MASK) shl COLOR_BLUE_SHIFT) or
                    ((green and BYTE_MASK) shl COLOR_GREEN_SHIFT) or
                    (red and BYTE_MASK)
        )

        return this
    }

    override fun setColor(color: Color): PackedDrawBuffer {
        return setColor(
            color.red,
            color.green,
            color.blue,
            (color.alpha * SimpleColor.MAX_RGB_VALUE).toInt()
        )
    }

    override fun setTexture(u: Float, v: Float): PackedDrawBuffer {
        val offset = beginElement(VertexFormatElement.UV)
        putFloat(offset, u)
        putFloat(offset + Float.SIZE_BYTES, v)

        return this
    }

    override fun setTranslation(x: Float, y: Float, z: Float): PackedDrawBuffer {
        check(!closed) { CLOSED_MESSAGE }
        this.xOffset = x
        this.yOffset = y
        this.zOffset = z

        return this
    }

    override fun setNormal(x: Float, y: Float, z: Float): PackedDrawBuffer {
        val offset = beginElement(VertexFormatElement.NORMAL)
        putByte(offset, (x * Byte.MAX_VALUE).toInt().toByte())
        putByte(offset + 1, (y * Byte.MAX_VALUE).toInt().toByte())
        putByte(offset + 2, (z * Byte.MAX_VALUE).toInt().toByte())

        return this
    }

    private fun beginElement(element: VertexFormatElement): Int {
        check(!closed) { CLOSED_MESSAGE }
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
            throw DrawBufferOverflowException(
                "DrawBuffer overflow! Required ${offset + size} bytes, but capacity is only ${storage.capacity} bytes."
            )
        }

        return offset.toInt()
    }

    private fun endWriting() {
        check(!closed) { CLOSED_MESSAGE }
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
        check(!closed) { CLOSED_MESSAGE }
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

    class DrawBufferOverflowException(
        message: String
    ) : RuntimeException(message)

    object Factory : DrawBuffer.Factory {

        override fun create(mode: DrawerMode, format: VertexFormat, bufferSize: Int): DrawBuffer {
            return PackedDrawBuffer(mode, format, bufferSize)
        }
    }

    companion object {

        private const val CLOSED_MESSAGE = "Draw buffer is closed"
        private const val COLOR_ALPHA_SHIFT = 24
        private const val COLOR_BLUE_SHIFT = 16
        private const val COLOR_GREEN_SHIFT = 8
        private const val BYTE_MASK = 0xFF

        fun byteCapacity(bufferSize: Int): Int {
            require(bufferSize >= 0) { "Draw buffer capacity must be nonnegative" }
            if (bufferSize > Int.MAX_VALUE / Float.SIZE_BYTES) throw ArithmeticException("Draw buffer capacity overflow")

            return bufferSize * Float.SIZE_BYTES
        }
    }
}
