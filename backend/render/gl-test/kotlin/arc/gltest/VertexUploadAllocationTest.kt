package arc.gltest

import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import com.ditchoom.buffer.DirectJvmBuffer
import com.sun.management.ThreadMXBean
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.lang.management.ManagementFactory
import java.nio.ByteBuffer

/** Measures heap bytes per legacy buffer + VAO upload/close, not draw or GPU time. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
@EnabledIfSystemProperty(named = "arc.tests.vertexUploads", matches = "true")
class VertexUploadAllocationTest {

    @Test
    fun measuresArrayCreation() = withPassContext {
        val meter = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
        assumeTrue(meter != null && meter.isThreadAllocatedMemorySupported)
        val enabled = meter.isThreadAllocatedMemoryEnabled
        meter.isThreadAllocatedMemoryEnabled = true
        try {
            val layout = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
            val source = DirectJvmBuffer(ByteBuffer.allocateDirect(3 * layout.nextOffset))
            fun upload() {
                LegacyArray(DrawerMode.TRIANGLES, layout, source, 3).close()
            }
            repeat(WARMUP) { upload() }
            var lowest = Long.MAX_VALUE
            repeat(TRIALS) {
                val before = meter.currentThreadAllocatedBytes
                repeat(SAMPLES) { upload() }
                lowest = minOf(lowest, meter.currentThreadAllocatedBytes - before)
            }
            println("Legacy VAO creation and release: ${lowest / SAMPLES} JVM heap bytes per upload")
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            meter.isThreadAllocatedMemoryEnabled = enabled
        }
    }

    private companion object {

        const val WARMUP = 1_024
        const val SAMPLES = 512
        const val TRIALS = 3
    }
}
