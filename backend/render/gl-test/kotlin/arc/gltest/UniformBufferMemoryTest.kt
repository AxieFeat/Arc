package arc.gltest

import com.ditchoom.buffer.DirectJvmBuffer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer

/** The LWJGL allocation report counts live engine staging bytes, not driver memory or JVM buffers. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
@EnabledIfSystemProperty(named = "org.lwjgl.util.DebugAllocator", matches = "true")
class UniformBufferMemoryTest {

    @Test
    fun directUploadsNeedNoStagingAndWritersReserveOnlyTheirRange() = withPbuffer {
        val before = stagingBytes()
        val buffer = NativeUniformBuffer(64 * 1024)
        try {
            buffer.update(DirectJvmBuffer(ByteBuffer.allocateDirect(16)))
            assertEquals(before, stagingBytes())
            buffer.update(16) { writeByte(1) }
            assertEquals(before + 16, stagingBytes())
        } finally {
            buffer.cleanup()
        }
        assertEquals(before, stagingBytes())
    }

    private fun stagingBytes(): Long {
        val owner = NativeUniformBuffer::class.java.name
        var total = 0L
        MemoryUtil.memReport { _, bytes, _, _, trace ->
            if (trace.any { it.className == owner }) total += bytes
        }
        return total
    }
}
