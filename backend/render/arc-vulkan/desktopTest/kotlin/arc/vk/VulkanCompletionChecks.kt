package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import arc.graphics.RenderContext
import arc.vk.util.VkUtils.vkCheck
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.lwjgl.vulkan.VK10

/** Completion is a property of a submitted frame, not of whichever frame happens to be recording. */
internal object VulkanCompletionChecks {

    private const val BUFFERS = 8
    private const val BYTES = Int.SIZE_BYTES
    private const val RED = 0xFFFF0000.toInt()
    private const val BLUE = 0xFF0000FF.toInt()

    fun verify(application: Application) {
        verifyCapture(application)
        verifyTimers(application.renderContext)
    }

    private fun verifyCapture(application: Application) {
        val context = application.renderContext
        DriverLifetime().use { lifetime ->
            val recording = Recording(context, lifetime)
            context.beginFrame()
            try {
                context.clearTarget(1f, 0f, 0f, 1f)
                recording.copyOriginals()
            } finally {
                context.endFrame()
            }

            context.beginFrame()
            try {
                context.clearTarget(0f, 0f, 1f, 1f)
                assertEquals(RED, application.captureFrame().argb(0, 0))
                recording.updateAfterCapture()
                // Capturing the previous image again must not make the current, unsubmitted copy readable.
                assertEquals(RED, application.captureFrame().argb(0, 0))
                assertFalse(recording.read.isReady)
                assertThrows(IllegalStateException::class.java) { recording.read.read() }
            } finally {
                context.endFrame()
            }

            assertEquals(BLUE, application.captureFrame().argb(0, 0))
            assertTrue(recording.read.isReady)
            assertArrayEquals(recording.expected, recording.read.read())
        }
    }

    private fun verifyTimers(context: RenderContext) {
        if (!context.capabilities.timestamps) return
        context.device.createGpuTimer(1).use { timer ->
            assertNull(timer.poll())
            repeat(2) {
                context.beginFrame()
                try {
                    assertTrue(timer.begin())
                    timer.end()
                    assertFalse(timer.begin())
                    // The query may still hold its result from the preceding cycle until this command buffer executes.
                    assertNull(timer.poll())
                } finally {
                    context.endFrame()
                }

                // Deterministically finish the GPU work without advancing Arc's frame or updating its completion cache.
                vkCheck(VK10.vkQueueWaitIdle(VkApplication.renderContext.gpu.graphics), "Finish timed test submission")
                val duration = checkNotNull(timer.poll()) { "A submitted timestamp remained unavailable with no new frame" }
                assertTrue(duration >= 0L)
                assertNull(timer.poll())
            }
        }
    }

    private class Recording(context: RenderContext, lifetime: DriverLifetime) {

        private val half = BUFFERS * BYTES
        val expected = ByteArray(half * 2)
        val read = lifetime.acquire {
            context.device.createBuffer(BufferDescription(expected.size.toLong(), setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK))
        }
        private val inputs = Array(BUFFERS) {
            lifetime.acquire {
                context.device.createBuffer(BufferDescription(BYTES.toLong(), setOf(BufferUsage.TRANSFER_SOURCE), MemoryUsage.DYNAMIC))
            }
        }
        private val data = BufferFactory.Default.allocate(BYTES, ByteOrder.LITTLE_ENDIAN)

        init {
            lifetime.defer { data.freeNativeMemory() }
        }

        fun copyOriginals() {
            inputs.forEachIndexed { index, buffer ->
                val offset = index * BYTES
                data.position(0)
                repeat(BYTES) { byte ->
                    val value = (offset + byte).toByte()
                    expected[offset + byte] = value
                    expected[half + offset + byte] = value
                    data.writeByte(value)
                }
                data.position(0)
                buffer.write(data)
                buffer.copyTo(read, BYTES.toLong(), destinationOffset = offset.toLong())
            }
        }

        fun updateAfterCapture() {
            inputs.forEachIndexed { index, buffer ->
                val offset = half + index * BYTES
                val value = (index + half).toByte()
                expected[offset + 1] = value
                data.position(0)
                data.writeByte(value)
                data.position(0)
                buffer.write(data, offset = 1, bytes = 1)
                buffer.copyTo(read, BYTES.toLong(), destinationOffset = offset.toLong())
            }
        }
    }
}
