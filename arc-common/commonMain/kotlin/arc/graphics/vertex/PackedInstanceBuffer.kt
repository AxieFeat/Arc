package arc.graphics.vertex

import arc.graphics.BufferRange
import arc.util.Color
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import com.ditchoom.buffer.PlatformBuffer
import korlibs.math.geom.Matrix4

internal class PackedInstanceBuffer private constructor(
    override val range: BufferRange,
    override val format: VertexFormat,
    override val capacity: Int,
    private val ownsBuffer: Boolean
) : InstanceBuffer {

    private val stride = format.nextOffset
    private val scratch = BufferFactory.Default.allocate(stride * capacity, ByteOrder.LITTLE_ENDIAN)
    private var writing = false
    private var closed = false

    override var count = 0
        private set

    override val activeBytes get() = count * stride

    override fun update(block: InstanceWriter.() -> Unit) = publish(0, capacity, true, block)

    override fun update(first: Int, count: Int, block: InstanceWriter.() -> Unit) {
        require(first >= 0 && count >= 0 && first <= this.count - count) { "Instance update exceeds active range" }
        publish(first, count, false, block)
    }

    private fun publish(first: Int, limit: Int, replace: Boolean, block: InstanceWriter.() -> Unit) {
        check(!writing && !closed && stride == format.nextOffset) { "Invalid instance buffer state" }
        writing = true
        val writer = PackedInstanceWriter(scratch, stride, limit)
        try {
            writer.block()
            require(replace || writer.count == limit) { "Incomplete instance update" }
            range.buffer.write(scratch, range.offset + first * stride, writer.count * stride)
            if (replace) count = writer.count
        } finally {
            writer.finish()
            writing = false
        }
    }

    override fun publish(count: Int) {
        check(!closed && !writing && stride == format.nextOffset)
        require(count in 0..capacity)
        range.buffer.requireInitialized(range.offset, count.toLong() * stride)
        this.count = count
    }

    override fun checkRange(first: Int, count: Int) {
        check(!closed && stride == format.nextOffset) { "Invalid instance buffer" }
        require(first >= 0 && count >= 0 && first <= this.count - count) { "Instance range exceeds active count" }
    }

    override fun cleanup() {
        if (closed) return
        check(!writing)
        if (ownsBuffer) range.buffer.cleanup()
        scratch.freeNativeMemory()
        closed = true
    }

    object Factory : InstanceBuffer.Factory {

        override fun create(range: BufferRange, format: VertexFormat, capacity: Int, owned: Boolean): InstanceBuffer {
            require(capacity > 0 && format.nextOffset > 0 && capacity.toLong() * format.nextOffset <= Int.MAX_VALUE)
            return PackedInstanceBuffer(range, format, capacity, owned)
        }
    }
}

@Suppress("MagicNumber")
private class PackedInstanceWriter(
    private val storage: PlatformBuffer,
    private val stride: Int,
    private val limit: Int
) : InstanceWriter {

    private var active = true
    var count = 0
        private set

    override fun add(matrix: Matrix4, color: Color?) {
        require(stride == if (color == null) 64 else 68) { "Unexpected transform stride" }
        val offset = next()
        storage[offset] = matrix.v00
        storage[offset + 4] = matrix.v10
        storage[offset + 8] = matrix.v20
        storage[offset + 12] = matrix.v30
        storage[offset + 16] = matrix.v01
        storage[offset + 20] = matrix.v11
        storage[offset + 24] = matrix.v21
        storage[offset + 28] = matrix.v31
        storage[offset + 32] = matrix.v02
        storage[offset + 36] = matrix.v12
        storage[offset + 40] = matrix.v22
        storage[offset + 44] = matrix.v32
        storage[offset + 48] = matrix.v03
        storage[offset + 52] = matrix.v13
        storage[offset + 56] = matrix.v23
        storage[offset + 60] = matrix.v33
        if (color != null) {
            storage[offset + 64] = color.red.toByte()
            storage[offset + 65] = color.green.toByte()
            storage[offset + 66] = color.blue.toByte()
            storage[offset + 67] = (color.alpha * 255).toInt().toByte()
        }
    }

    override fun add(record: ByteArray) {
        require(record.size == stride) { "Expected $stride bytes per instance" }
        val offset = next()
        for (i in record.indices) storage[offset + i] = record[i]
    }

    private fun next(): Int {
        check(active) { "Instance update has ended" }
        require(count < limit) { "Instance capacity exceeded ($limit)" }
        return count++ * stride
    }

    fun finish() {
        active = false
    }
}
