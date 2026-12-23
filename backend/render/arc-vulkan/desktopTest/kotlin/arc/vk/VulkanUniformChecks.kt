package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.shader.UniformBuffer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows

internal object VulkanUniformChecks {

    private const val VERTEX = """
        layout(location = 0) in vec3 position;
        void main() { gl_Position = vec4(position, 1.0); }
    """
    private const val FRAGMENT = """
        layout(std140) uniform Colors { vec4 tint; };
        out vec4 color;
        void main() { color = tint; }
    """

    fun verify(application: Application) {
        verifyWriterRollback(application)
        VulkanUniformBlockChecks.verify(application)
    }

    private fun verifyWriterRollback(application: Application) {
        val context = application.renderContext
        DriverLifetime().use { lifetime ->
            val shader = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, FRAGMENT) }
            val buffer = lifetime.acquire { UniformBuffer.of(4 * Float.SIZE_BYTES) }
            buffer.update {
                writeFloat(1f)
                writeFloat(0f)
                writeFloat(0f)
                writeFloat(1f)
            }
            shader.uploadUniformBuffer("Colors", buffer)
            context.beginFrame()
            try {
                context.clearTarget(0f, 0f, 0f, 1f, depth = true)
                shader.bind()
                VulkanDrawChecks.drawTriangle(context)
                editBusyBuffer(buffer)
                // The second draw needs a new allocation and must republish only the committed CPU bytes.
                context.clearTarget(0f, 0f, 0f, 1f, depth = true)
                VulkanDrawChecks.drawTriangle(context)
            } finally {
                context.endFrame()
            }
            val image = application.captureFrame()
            assertEquals(0xFFFF00FF.toInt(), image.argb(image.width / 2, image.height / 2))
        }
    }

    private fun editBusyBuffer(buffer: UniformBuffer) {
        assertThrows(IllegalStateException::class.java) {
            buffer.update(Float.SIZE_BYTES, Float.SIZE_BYTES) {
                writeFloat(1f)
                error("Cancel green channel update")
            }
        }
        buffer.update(2 * Float.SIZE_BYTES, 2 * Float.SIZE_BYTES) {
            assertThrows(IllegalStateException::class.java) { buffer.update(this) }
            assertThrows(IllegalStateException::class.java) { buffer.update(0) {} }
            assertThrows(IllegalStateException::class.java) { buffer.cleanup() }
            writeFloat(1f)
        }
    }
}
