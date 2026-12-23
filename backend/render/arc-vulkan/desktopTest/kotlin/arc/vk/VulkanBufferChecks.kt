package arc.vk

import arc.DriverLifetime
import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import arc.graphics.RenderContext
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse

@Suppress("MagicNumber") // Byte offsets and patterns exercise overlapping uses of a single allocation.
internal object VulkanBufferChecks {

    fun copyUpdatedRanges(context: RenderContext) {
        DriverLifetime().use { lifetime ->
            val usages = setOf(BufferUsage.TRANSFER_SOURCE, BufferUsage.TRANSFER_DESTINATION)
            val work = lifetime.acquire { context.device.createBuffer(BufferDescription(8, usages, MemoryUsage.DYNAMIC)) }
            val read = lifetime.acquire {
                context.device.createBuffer(BufferDescription(12, setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK))
            }
            val data = BufferFactory.Default.allocate(8, ByteOrder.LITTLE_ENDIAN)
            lifetime.defer { data.freeNativeMemory() }
            data.writeInt(0x04030201)
            data.writeInt(0x08070605)
            data.position(0)
            work.write(data)

            context.beginFrame()
            try {
                work.copyTo(read, 4)
                // Force a partial staged write to an allocation already referenced by this in-flight frame.
                data.position(4)
                work.write(data, bytes = 4)
                work.copyTo(work, 4, destinationOffset = 4)
                work.copyTo(read, 8, destinationOffset = 4)
                assertFalse(read.isReady)
            } finally {
                context.endFrame()
            }
            assertArrayEquals(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8, 5, 6, 7, 8), read.read())
        }
    }
}
