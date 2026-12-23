package arc.vk.shader

import java.nio.ByteBuffer

/** The canonical std140 bytes. A published slice remains valid until a raw component word changes. */
internal class NamedUniformWords(private val data: ByteBuffer) {

    var dirty = true
        private set

    fun markPublished() {
        dirty = false
    }

    fun writeInt(offset: Int, value: Int) {
        if (!dirty && data.getInt(offset) == value) return
        data.putInt(offset, value)
        dirty = true
    }

    fun writeFloat(offset: Int, value: Float) {
        writeInt(offset, value.toRawBits())
    }

    fun writePair(offset: Int, x: Float, y: Float) {
        if (!dirty && samePair(offset, x, y)) return
        data.putFloat(offset, x).putFloat(offset + WORD, y)
        dirty = true
    }

    fun writeTriple(offset: Int, x: Float, y: Float, z: Float) {
        if (!dirty && samePair(offset, x, y) && same(offset + 2 * WORD, z)) return
        data.putFloat(offset, x).putFloat(offset + WORD, y).putFloat(offset + 2 * WORD, z)
        dirty = true
    }

    fun writeColumn(offset: Int, x: Float, y: Float, z: Float, w: Float) {
        if (!dirty && samePair(offset, x, y) && samePair(offset + 2 * WORD, z, w)) return
        data.putFloat(offset, x).putFloat(offset + WORD, y).putFloat(offset + 2 * WORD, z).putFloat(offset + 3 * WORD, w)
        dirty = true
    }

    private fun samePair(offset: Int, x: Float, y: Float): Boolean = same(offset, x) && same(offset + WORD, y)

    private fun same(offset: Int, value: Float): Boolean = data.getInt(offset) == value.toRawBits()

    private companion object {

        const val WORD = Float.SIZE_BYTES
    }
}
