package arc.graphics.vertex

import arc.util.Color
import com.ditchoom.buffer.PlatformBuffer
import korlibs.math.geom.Matrix4

@Suppress("MagicNumber") // Offsets match the packed matrix and color attributes.
internal class PackedInstanceWriter(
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
        for (i in record.indices) {
            storage[offset + i] = record[i]
        }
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
