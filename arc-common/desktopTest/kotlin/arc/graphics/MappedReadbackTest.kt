package arc.graphics

import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.memAddress
import org.lwjgl.system.MemoryUtil.memGetInt
import org.lwjgl.system.MemoryUtil.memPutInt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class MappedReadbackTest {

    @Test
    fun copiesNativeBytesOnce() {
        MemoryStack.stackPush().use { stack ->
            val memory = stack.malloc(4).put(byteArrayOf(1, 2, 3, 4)).flip()
            val output = byteArrayOf(-1, -1, -1, -1)
            var unmapped = 0
            copyReadbackAddress(output, 1, 2, { memAddress(memory) + 1L }) { unmapped++; true }
            assertContentEquals(byteArrayOf(-1, 2, 3, -1), output)
            assertEquals(1, unmapped)
            assertFailsWith<IllegalStateException> {
                copyReadbackAddress(output, 1, 2, { memAddress(memory) }) {
                    unmapped++
                    false
                }
            }
            assertEquals(2, unmapped)
            assertContentEquals(byteArrayOf(-1, 1, 2, -1), output)
        }
    }

    @Test
    fun neverReadsUnmappedMemory() {
        val output = byteArrayOf(-1, -1)
        var maps = 0
        var unmaps = 0
        val missing = { maps++; 0L }
        val close = { unmaps++; true }
        assertFailsWith<IllegalArgumentException> { checkedReadbackLength(Long.MAX_VALUE, 1) }
        assertFailsWith<IllegalArgumentException> { copyReadbackAddress(output, 1, 2, missing, close) }
        copyReadbackAddress(output, 2, 0, missing, close)
        assertEquals(0, maps)
        assertFailsWith<IllegalStateException> { copyReadbackAddress(output, 1, 1, missing, close) }
        assertEquals(1, maps)
        assertEquals(0, unmaps)
        assertContentEquals(byteArrayOf(-1, -1), output)
    }

    @Test
    fun scopesNativeBindingOutput() {
        val stack = MemoryStack.stackGet()
        val previous = stack.pointer
        assertEquals(4, queryTransferBinding { output ->
            assertEquals(0, memGetInt(output))
            memPutInt(output, 4)
        })
        assertEquals(previous, stack.pointer)
        val fault = IllegalStateException("Driver getter failed")
        assertSame(fault, assertFailsWith<IllegalStateException> { queryTransferBinding { throw fault } })
        assertEquals(previous, stack.pointer)
    }

    @Test
    fun unmapsAfterCopyFailure() {
        val primary = IllegalArgumentException("Invalid destination view")
        val secondary = IllegalStateException("Driver unmap failed")
        var count = 0
        val failure = assertFailsWith<IllegalArgumentException> {
            finishReadMapping({ count++; throw secondary }) { throw primary }
        }
        assertSame(primary, failure)
        assertEquals(listOf(secondary), failure.suppressedExceptions)
        assertEquals(1, count)
        val output = byteArrayOf(-1, -1, -1)
        assertFailsWith<java.nio.BufferUnderflowException> {
            copyReadbackView(output, 0, 2, { java.nio.ByteBuffer.allocate(1) }) { count++; true }
        }
        assertContentEquals(byteArrayOf(-1, -1, -1), output)
        assertEquals(2, count)
    }
}
