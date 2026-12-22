package arc.sample

import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

internal class LightBlockSampleTest {

    @Test
    fun packsExactStd140Records() {
        val capacity = 128
        val stride = 32
        val blockBytes = capacity * stride
        val guard = Float.SIZE_BYTES
        val total = blockBytes + 2 * guard
        val sentinel: Byte = 90
        val buffer = BufferFactory.Default.allocate(total, ByteOrder.LITTLE_ENDIAN)
        try {
            repeat(total) { buffer[it] = sentinel }
            buffer.position(guard)
            packLightBlock(buffer)
            assertEquals(guard + blockBytes, buffer.position())

            buffer.position(guard)
            val red = floatArrayOf(1f, 0f, 0f, 1f, 1f, 2f, -1f, 4f)
            val green = floatArrayOf(0f, 1f, 0f, 1f, -1f, 0f, 3f, 8f)
            assertContentEquals(red, FloatArray(red.size) { buffer.readFloat() })
            assertContentEquals(green, FloatArray(green.size) { buffer.readFloat() })
            for (index in guard + 2 * stride until guard + blockBytes) {
                assertEquals(0.toByte(), buffer[index])
            }
            repeat(guard) { index ->
                assertEquals(sentinel, buffer[index])
                assertEquals(sentinel, buffer[guard + blockBytes + index])
            }
        } finally {
            buffer.freeNativeMemory()
        }
    }

    @Test
    fun rejectsShortBlockBeforeWriting() {
        val blockBytes = 4096
        val buffer = BufferFactory.Default.allocate(blockBytes)
        try {
            buffer.position(1)
            assertFailsWith<IllegalArgumentException> { packLightBlock(buffer) }
            assertEquals(1, buffer.position())
        } finally {
            buffer.freeNativeMemory()
        }
    }
}
