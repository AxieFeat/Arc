package arc.gltest

import arc.ArcObjectProvider
import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.GraphicsBuffer
import arc.graphics.MemoryUsage
import com.ditchoom.buffer.DirectJvmBuffer
import com.sun.management.ThreadMXBean
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.lang.management.ManagementFactory
import java.nio.ByteBuffer

/** Compare CPU heap bytes for the same completed GPU range, not transfer time or video memory. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
@EnabledIfSystemProperty(named = "arc.tests.readbackAllocations", matches = "true")
class ReadbackAllocationTest {

    @Test
    fun avoidsPerReadResultArrays() = withPbuffer {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        val device = NativeContext.device
        val meter = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
        assumeTrue(meter != null && meter.isThreadAllocatedMemorySupported)
        val enabled = meter.isThreadAllocatedMemoryEnabled
        try {
            meter.isThreadAllocatedMemoryEnabled = true
            val source = BufferDescription(BYTES.toLong(), setOf(BufferUsage.TRANSFER_SOURCE), MemoryUsage.STREAM)
            val target = BufferDescription(BYTES.toLong(), setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK)
            device.createBuffer(source).use { upload ->
                device.createBuffer(target).use { download ->
                    val reference = ByteArray(BYTES) { it.toByte() }
                    upload.write(DirectJvmBuffer(ByteBuffer.allocateDirect(BYTES).put(reference).flip()))
                    upload.copyTo(download, BYTES.toLong())
                    assertArrayEquals(reference, download.read())
                    compareReadPaths(meter, download, reference)
                }
            }
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            meter.isThreadAllocatedMemoryEnabled = enabled
            NativeContext.releaseDevice()
        }
    }

    private fun compareReadPaths(meter: ThreadMXBean, buffer: GraphicsBuffer, reference: ByteArray) {
        val output = ByteArray(reference.size)
        val allocated = measure(meter) { buffer.read().copyInto(output) }
        assertArrayEquals(reference, output)
        output.fill(0)
        val reused = measure(meter) { buffer.readInto(output) }
        assertArrayEquals(reference, output)
        println("Readback: $allocated vs $reused JVM heap bytes for $SAMPLES reads of $BYTES bytes (fresh vs reused output)")
        assertTrue(allocated - reused >= SAMPLES.toLong() * BYTES * 3 / 4) { "Expected caller-owned readback to avoid result arrays" }
        assertTrue(reused <= SAMPLES.toLong() * MAX_REUSED_HEAP) { "Unexpected per-read wrappers in the caller-owned path: $reused bytes" }
    }

    private inline fun measure(meter: ThreadMXBean, read: () -> Unit): Long {
        repeat(WARMUP) { read() }
        var lowest = Long.MAX_VALUE
        repeat(TRIALS) {
            val before = meter.currentThreadAllocatedBytes
            repeat(SAMPLES) { read() }
            lowest = minOf(lowest, meter.currentThreadAllocatedBytes - before)
        }
        return lowest
    }

    private companion object {

        const val BYTES = 4096
        const val SAMPLES = 1024
        const val WARMUP = 2048
        const val TRIALS = 3
        const val MAX_REUSED_HEAP = 32
    }
}
