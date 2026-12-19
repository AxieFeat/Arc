package arc.samples

import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.IndexedCommands
import arc.graphics.MemoryUsage
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.util.Color
import korlibs.math.geom.Matrix4
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
internal class GeometryTest : GeometryFixture() {

    @Test
    fun validatesBeforeAllocation() {
        val usage = mutableSetOf(BufferUsage.VERTEX)
        for (size in listOf(0L, -1L, 0xffffffffL, Long.MAX_VALUE)) {
            assertFailsWith<IllegalArgumentException> { device.createBuffer(BufferDescription(size, usage)) }
        }
        assertFailsWith<IllegalArgumentException> { device.createBuffer(BufferDescription(8, usage, MemoryUsage.READBACK)) }
        assertFailsWith<IllegalArgumentException> { device.createBuffer(BufferDescription(8, setOf(BufferUsage.INDIRECT))) }
        assertEquals(0, device.commands)
        val buffer = device.createBuffer(BufferDescription(8, usage))
        usage.clear()
        assertTrue(BufferUsage.VERTEX in buffer.usage)
        assertFailsWith<IllegalArgumentException> { BufferRange(buffer, Long.MAX_VALUE, 2) }
        assertFailsWith<IllegalArgumentException> { buffer.copyTo(buffer, 1) }
        assertEquals(1, device.commands)
    }

    @Test
    fun indirectRanges() {
        context.limits = context.limits.copy(maxIndirectDraws = 2)
        val buffer = device.createBuffer(BufferDescription(48, setOf(BufferUsage.INDIRECT)))
        val arguments = BufferRange(buffer, 4)
        val count = BufferRange(buffer, 0, 4)
        assertEquals(44L, IndexedCommands(arguments, 2, 24, count).bytes)
        assertFailsWith<IllegalArgumentException> { IndexedCommands(arguments, 2, 28) }
        assertFailsWith<IllegalArgumentException> { IndexedCommands(arguments, 2, 22) }
        assertFailsWith<IllegalArgumentException> { IndexedCommands(BufferRange(buffer, 1), 1) }
        assertFailsWith<IllegalArgumentException> { IndexedCommands(arguments, 1, count = BufferRange(buffer, 47)) }
        assertFailsWith<IllegalArgumentException> { IndexedCommands(arguments, Int.MAX_VALUE, Int.MAX_VALUE - 3) }
        buffer.close()
    }

    @Test
    fun tracksInitializedSpans() {
        val usage = setOf(BufferUsage.TRANSFER_SOURCE, BufferUsage.TRANSFER_DESTINATION)
        val storage = device.createBuffer(BufferDescription(16, usage))
        packed(8) { data ->
            data.position(4)
            assertFailsWith<IllegalArgumentException> { storage.write(data, Long.MAX_VALUE) }
            assertFailsWith<IllegalArgumentException> { storage.write(data, bytes = 5) }
            storage.write(data, 0)
            storage.write(data, 8)
            assertFailsWith<IllegalArgumentException> { storage.requireInitialized(0, 12) }
            storage.write(data, 4)
            storage.requireInitialized(0, 12)
            assertFailsWith<IllegalArgumentException> { storage.copyTo(storage, 8, 0, 4) }
            assertEquals(4, data.position())
        }
        assertEquals(4, device.commands)
        storage.close()
        assertFailsWith<IllegalStateException> { storage.requireInitialized(0, 1) }
        context.resourceGeneration++
        assertFailsWith<IllegalStateException> { device.createBuffer(BufferDescription(8, usage)) }
    }

    @Test
    fun publishesOnlyCompleteRecords() {
        val format = InstanceFormat.TRANSFORM_COLOR
        InstanceBuffer.create(format, 2, device = device).use { instances ->
            instances.update {
                add(Matrix4(), Color.WHITE)
                add(Matrix4(), Color.BLACK)
            }
            val storage = instances.range.buffer as Memory
            val previous = storage.data.copyOf()
            assertFailsWith<IllegalArgumentException> { instances.update(0, 2) { add(Matrix4(), Color.BLACK) } }
            assertFailsWith<IllegalArgumentException> { instances.update { repeat(3) { add(Matrix4(), Color.RED) } } }
            assertFailsWith<IllegalStateException> { instances.update { error("aborted") } }
            assertContentEquals(previous, storage.data)
            assertEquals(2, instances.count)
            instances.update(1, 1) { add(Matrix4(), Color.WHITE) }
            assertContentEquals(previous.copyOfRange(0, 68), storage.data.copyOfRange(0, 68))
            assertEquals((-1).toByte(), storage.data[132])
            assertFailsWith<IllegalArgumentException> { instances.checkRange(Int.MAX_VALUE, 1) }
            instances.update {}
            assertEquals(0, instances.count)
            assertEquals(0, instances.activeBytes)
        }
    }

    @Test
    fun packsCustomAndBorrowedData() {
        val storage = device.createBuffer(BufferDescription(96, setOf(BufferUsage.VERTEX))) as Memory
        val format = VertexFormat.builder().add(VertexFormatElement.COLOR).build()
        InstanceBuffer.view(BufferRange(storage, 8, 8), format, 2).use { instances ->
            instances.update {
                add(byteArrayOf(1, 2, 3, 4))
                add(byteArrayOf(5, 6, 7, 8))
            }
            assertFailsWith<IllegalArgumentException> { instances.update { add(byteArrayOf(1)) } }
            assertEquals(2, instances.count)
        }
        storage.requireInitialized(8, 8)
        assertContentEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8), storage.data.copyOfRange(8, 16))
        InstanceBuffer.view(BufferRange(storage, 16), InstanceFormat.TRANSFORM, 1).use { instances ->
            instances.update { add(Matrix4()) }
            assertEquals(64, instances.activeBytes)
        }
    }
}
