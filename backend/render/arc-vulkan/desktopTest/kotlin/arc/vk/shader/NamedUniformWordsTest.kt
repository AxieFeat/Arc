package arc.vk.shader

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NamedUniformWordsTest {

    @Test
    fun keepsExactScalarBits() {
        val data = ByteBuffer.allocate(16).order(ByteOrder.nativeOrder())
        val words = NamedUniformWords(data)
        val negativeZero = -0f
        val nanBits = 0x7FC00001
        val otherNanBits = 0x7FC00002
        words.writeFloat(0, Float.fromBits(nanBits))
        words.writeInt(4, -1)
        words.markPublished()
        words.writeFloat(0, Float.fromBits(nanBits))
        words.writeInt(4, -1)
        words.writeFloat(8, 0f)
        assertFalse(words.dirty)

        words.writeFloat(0, Float.fromBits(otherNanBits))
        assertTrue(words.dirty)
        assertEquals(otherNanBits, data.getInt(0))
        words.markPublished()
        words.writeFloat(8, negativeZero)
        assertTrue(words.dirty)
        assertEquals(Int.MIN_VALUE, data.getInt(8))
        words.markPublished()
        words.writeFloat(8, negativeZero)
        assertFalse(words.dirty)
        words.writeInt(4, 0)
        assertTrue(words.dirty)
    }

    @Test
    fun comparesCompleteColumns() {
        val data = ByteBuffer.allocate(64).order(ByteOrder.nativeOrder())
        val words = NamedUniformWords(data)
        words.writePair(0, 1f, 2f)
        words.writeTriple(16, 1f, 2f, 3f)
        words.writeColumn(32, 1f, 2f, 3f, 4f)
        words.markPublished()
        words.writePair(0, 1f, 2f)
        words.writeTriple(16, 1f, 2f, 3f)
        words.writeColumn(32, 1f, 2f, 3f, 4f)
        assertFalse(words.dirty)

        words.writePair(0, 1f, -2f)
        assertTrue(words.dirty)
        words.markPublished()
        words.writeTriple(16, 1f, 2f, -3f)
        assertTrue(words.dirty)
        words.markPublished()
        val lastComponent = -4f
        words.writeColumn(32, 1f, 2f, 3f, lastComponent)
        assertTrue(words.dirty)
        assertEquals(-2f, data.getFloat(Float.SIZE_BYTES))
        assertEquals(-3f, data.getFloat(16 + 2 * Float.SIZE_BYTES))
        assertEquals(lastComponent, data.getFloat(32 + 3 * Float.SIZE_BYTES))
        assertEquals(0, data.getInt(16 + 3 * Float.SIZE_BYTES))
    }
}
