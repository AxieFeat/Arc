package arc.vk

import arc.DriverLifetime
import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.GraphicsBuffer
import arc.graphics.MemoryUsage
import arc.graphics.RenderContext
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertThrows

/** Mapped reads must preserve source offsets, caller-owned guard bytes and the submission fence contract. */
internal object VulkanReadIntoChecks {

    private const val BYTES = 4096
    private const val CHUNK = 1024
    private const val CALLS = 128
    private const val GUARD = 7
    private const val SOURCE_START = 11
    private const val READ_START = 19
    private const val PATTERN_SCALE = 17
    private const val READ_STRIDE = 31
    private const val SENTINEL: Byte = -41

    fun verify(context: RenderContext) {
        val expected = ByteArray(BYTES) { index -> (index * PATTERN_SCALE + index / 32).toByte() }
        DriverLifetime().use { lifetime ->
            val source = lifetime.acquire {
                context.device.createBuffer(BufferDescription(BYTES.toLong(), setOf(BufferUsage.TRANSFER_SOURCE)))
            }
            val read = lifetime.acquire {
                context.device.createBuffer(BufferDescription(BYTES.toLong(), setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK))
            }
            val data = BufferFactory.Default.allocate(BYTES, ByteOrder.LITTLE_ENDIAN)
            try {
                for (value in expected) {
                    data.writeByte(value)
                }
                data.position(0)
                source.write(data)
            } finally {
                data.freeNativeMemory()
            }
            val destination = ByteArray(CHUNK + GUARD * 2) { SENTINEL }
            context.beginFrame()
            try {
                source.copyTo(read, (BYTES - READ_START).toLong(), SOURCE_START.toLong(), READ_START.toLong())
                assertThrows(IllegalStateException::class.java) { read.readInto(destination, READ_START.toLong(), GUARD, CHUNK) }
            } finally {
                context.endFrame()
            }
            assertArrayEquals(ByteArray(destination.size) { SENTINEL }, destination)
            repeatMappedReads(read, destination, expected)
            val untouched = destination.copyOf()
            assertThrows(IllegalArgumentException::class.java) { read.readInto(destination, 0, GUARD, CHUNK) }
            assertThrows(IllegalArgumentException::class.java) { read.readInto(destination, READ_START.toLong(), destination.size, 1) }
            read.readInto(destination, BYTES.toLong(), destination.size, 0)
            assertArrayEquals(untouched, destination)
        }
    }

    private fun repeatMappedReads(read: GraphicsBuffer, destination: ByteArray, expected: ByteArray) {
        val result = ByteArray(destination.size) { SENTINEL }
        repeat(CALLS) { index ->
            val shift = (READ_STRIDE * index) % (BYTES - READ_START - CHUNK)
            val start = SOURCE_START + shift
            read.readInto(destination, (READ_START + shift).toLong(), GUARD, CHUNK)
            expected.copyInto(result, GUARD, start, start + CHUNK)
            assertArrayEquals(result, destination)
        }
    }
}
