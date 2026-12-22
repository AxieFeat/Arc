package arc.graphics

import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ImmediateTransfersTest {

    @Test
    fun matchingBindingsAreUntouched() {
        val commands = RecordingCommands()
        val transfers = ImmediateTransfers(commands, READ, WRITE)
        transfers.allocate(WRITE, 4L, MemoryUsage.DYNAMIC)
        transfers.write(WRITE, 0L, ByteBuffer.allocate(4), true)
        transfers.copy(READ, WRITE, 0L, 0L, 4L)
        assertContentEquals(byteArrayOf(1, 2), transfers.read(READ, 0, 2))
        val expectedQueries = 5
        assertEquals(expectedQueries, commands.queries)
        assertEquals(emptyList(), commands.binds)
    }

    @Test
    fun fillsOnlySelectedOutput() {
        val commands = RecordingCommands()
        val transfers = ImmediateTransfers(commands, READ, WRITE)
        val output = byteArrayOf(-1, -1, -1, -1)
        assertFailsWith<IllegalArgumentException> { transfers.readInto(READ, 0, output, 3, 2) }
        assertFailsWith<IllegalArgumentException> { transfers.readInto(READ, -1, output, 0, 0) }
        transfers.readInto(READ, 0, output, output.size, 0)
        assertEquals(0, commands.queries)
        assertContentEquals(byteArrayOf(-1, -1, -1, -1), output)
        transfers.readInto(READ, 0, output, 1, 2)
        assertEquals(1, commands.queries)
        assertContentEquals(byteArrayOf(-1, 1, 2, -1), output)
    }

    @Test
    fun restoresBindingsOnErrors() {
        val commands = RecordingCommands()
        val transfers = ImmediateTransfers(commands, READ, WRITE)
        commands.fail = true
        assertFailsWith<IllegalStateException> { transfers.copy(WRITE, READ, 0L, 0L, 2L) }
        assertEquals(listOf(READ to WRITE, WRITE to READ, WRITE to WRITE, READ to READ), commands.binds)
        commands.binds.clear()
        assertFailsWith<IllegalStateException> { transfers.read(WRITE, 0, 2) }
        assertEquals(listOf(READ to WRITE, READ to READ), commands.binds)
    }

    private class RecordingCommands : TransferCommands {

        val binds = mutableListOf<Pair<Int, Int>>()
        var queries = 0
        var fail = false

        override fun binding(target: Int): Int {
            queries++
            return target
        }

        override fun bind(target: Int, id: Int) {
            binds.add(target to id)
        }

        override fun reserve(size: Long, memory: MemoryUsage) {
            // Only external binding traffic is relevant in this recorder.
        }

        override fun update(offset: Long, data: ByteBuffer, orphan: Boolean) {
            // See reserve.
        }

        override fun transfer(from: Long, to: Long, bytes: Long) {
            check(!fail) { "Copy failed" }
        }

        override fun map(offset: Long, bytes: Long): ByteBuffer? = if (fail) null else ByteBuffer.wrap(byteArrayOf(1, 2))
        override fun unmap() = true
    }

    private companion object {

        const val READ = 1
        const val WRITE = 2
    }
}
