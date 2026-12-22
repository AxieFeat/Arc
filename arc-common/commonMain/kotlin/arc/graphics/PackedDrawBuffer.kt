package arc.graphics

import arc.graphics.vertex.PackedAttribute
import arc.graphics.vertex.PackedVertexFormat
import arc.graphics.vertex.VertexFormat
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
    mode: DrawerMode,
    format: PackedVertexFormat,
    bufferSize: Int,
    storage: PlatformBuffer = BufferFactory.Default.allocate(byteCapacity(bufferSize), ByteOrder.LITTLE_ENDIAN),
) : PackedVertexWriter(mode, format, bufferSize, storage) {

    private var xOffset = 0.0f
    private var yOffset = 0.0f
    private var zOffset = 0.0f

    override fun addVertex(x: Float, y: Float, z: Float): PackedDrawBuffer {
        val offset = beginElement(PackedAttribute.POSITION, startsVertex = true)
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
        val offset = beginElement(PackedAttribute.COLOR)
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
        val offset = beginElement(PackedAttribute.UV)
        putFloat(offset, u)
        putFloat(offset + Float.SIZE_BYTES, v)

        return this
    }

    override fun setOverlay(u: Short, v: Short): PackedDrawBuffer {
        val offset = beginElement(PackedAttribute.OVERLAY)
        putShort(offset, u)
        putShort(offset + Short.SIZE_BYTES, v)

        return this
    }

    override fun setTranslation(x: Float, y: Float, z: Float): PackedDrawBuffer {
        checkOpen()
        this.xOffset = x
        this.yOffset = y
        this.zOffset = z

        return this
    }

    override fun setNormal(x: Float, y: Float, z: Float): PackedDrawBuffer {
        val offset = beginElement(PackedAttribute.NORMAL)
        putByte(offset, (x * Byte.MAX_VALUE).toInt().toByte())
        putByte(offset + 1, (y * Byte.MAX_VALUE).toInt().toByte())
        putByte(offset + 2, (z * Byte.MAX_VALUE).toInt().toByte())

        return this
    }

    class DrawBufferOverflowException(
        message: String
    ) : RuntimeException(message)

    object Factory : DrawBuffer.Factory {

        override fun create(mode: DrawerMode, format: VertexFormat, bufferSize: Int): DrawBuffer {
            return PackedDrawBuffer(mode, PackedVertexFormat.capture(format), bufferSize)
        }
    }

    companion object {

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
