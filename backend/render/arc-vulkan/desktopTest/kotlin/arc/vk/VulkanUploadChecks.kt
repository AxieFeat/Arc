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

/** Snapshots expose any reordering of overlapping writes, gaps, full replacements or delayed uploads. */
@Suppress("MagicNumber") // Unaligned offsets and distinct byte patterns exercise page and range boundaries.
internal object VulkanUploadChecks {

    private const val BYTES = 8 * 1024 + 67
    private const val SAMPLES = 5
    private const val CURSOR = 3

    fun verify(context: RenderContext) {
        for (memory in listOf(MemoryUsage.DYNAMIC, MemoryUsage.STATIC)) {
            DriverLifetime().use { lifetime ->
                Recording(context, lifetime, memory).run()
            }
        }
    }

    private class Recording(private val context: RenderContext, lifetime: DriverLifetime, memory: MemoryUsage) {

        private val buffer = lifetime.acquire {
            context.device.createBuffer(BufferDescription(BYTES.toLong(), setOf(BufferUsage.TRANSFER_SOURCE), memory))
        }
        private val read = lifetime.acquire {
            val usage = setOf(BufferUsage.TRANSFER_DESTINATION)
            context.device.createBuffer(BufferDescription(SAMPLES.toLong() * BYTES, usage, MemoryUsage.READBACK))
        }
        private val input = BufferFactory.Default.allocate(BYTES + CURSOR, ByteOrder.LITTLE_ENDIAN).also { data ->
            lifetime.defer { data.freeNativeMemory() }
        }
        private val expected = ByteArray(BYTES)
        private val snapshots = ByteArray(SAMPLES * BYTES)
        private var samples = 0

        fun run() {
            write(0, BYTES, 1)
            context.beginFrame()
            try {
                capture()
                burst()
                write(7, 37, 3)
                write(33, 99, 5)
                write(0, BYTES, 7) // Supersede unsubmitted writes; a dynamic buffer also changes allocations here.
                write(BYTES - 8, 8, 11)
                capture()
                write(18, 4097, 13)
                write(4115, 4111, 17)
                write(0, 3, 19)
                capture()
                write(13, 61, 23)
            } finally {
                context.endFrame()
            }
            write(74, 113, 31) // This page has not been consumed by a command, even though its creation frame was submitted.
            context.beginFrame()
            try {
                capture()
                write(31, 37, 41) // Never used. Destruction must release the unsubmitted pages once.
                write(68, 11, 43)
            } finally {
                context.endFrame()
            }
            assertArrayEquals(snapshots, read.read())
        }

        private fun burst() {
            repeat(32) { index -> write(1 + index * 4, 4, index + 1) }
            write(13, 11, 67)
            write(120, 20, 71)
            write(0, 11, 73)
            write(2, 7, 79)
            write(701, 3, 83)
            write(3, 5, 89)
            capture()
        }

        private fun write(offset: Int, bytes: Int, seed: Int) {
            input.position(CURSOR)
            repeat(bytes) { index ->
                val value = (seed + index * 17).toByte()
                input.writeByte(value)
                expected[offset + index] = value
            }
            input.position(CURSOR)
            buffer.write(input, offset.toLong(), bytes)
        }

        private fun capture() {
            val offset = samples++ * BYTES
            buffer.copyTo(read, BYTES.toLong(), destinationOffset = offset.toLong())
            expected.copyInto(snapshots, offset)
        }
    }
}
