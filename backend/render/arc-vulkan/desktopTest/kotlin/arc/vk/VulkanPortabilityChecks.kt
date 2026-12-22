package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.DrawerMode
import arc.graphics.MemoryUsage
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.shader.ShaderInstance
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows

/** Exercise both the native conformant path and whichever geometry restrictions the real device reports. */
internal object VulkanPortabilityChecks {

    private const val VERTICES = 4
    private const val ODD_STRIDE = 5
    private const val WHITE = -1
    private const val BLACK = 0xFF000000.toInt()
    private const val VERTEX = """
        layout(location = 0) in vec4 tint;
        out vec4 paint;
        const vec2 quad[] = vec2[](vec2(-1, -1), vec2(1, -1), vec2(1, 1), vec2(-1, 1));
        void main() { gl_Position = vec4(quad[gl_VertexIndex], 0, 1); paint = tint; }
    """
    private const val FRAGMENT = """
        in vec4 paint;
        out vec4 color;
        void main() { color = paint; }
    """

    fun verify(application: Application) {
        val subset = VkApplication.physicalDevice.profile.portability
        val alignment = subset?.minVertexStrideAlignment ?: 1
        DriverLifetime().use { lifetime ->
            val shader = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, FRAGMENT) }
            val fan = mesh(application, lifetime, maxOf(4, alignment), DrawerMode.TRIANGLE_FAN)
            val fans = subset?.triangleFans ?: true
            val fanPixels = render(application, shader, fan, fans)
            assertEquals(if (fans) listOf(WHITE, WHITE) else listOf(BLACK, BLACK), fanPixels)

            val triangle = mesh(application, lifetime, ODD_STRIDE, DrawerMode.TRIANGLES)
            val odd = ODD_STRIDE % alignment == 0
            val trianglePixels = render(application, shader, triangle, odd)
            assertEquals(if (odd) setOf(WHITE, BLACK) else setOf(BLACK), trianglePixels.toSet())
        }
        VulkanPolygonModeChecks.verify(application)
    }

    private fun render(application: Application, shader: ShaderInstance, mesh: Mesh, supported: Boolean): List<Int> {
        val context = application.renderContext
        context.beginFrame()
        try {
            context.beginScopedPass().use {
                context.disableDepthTest()
                context.disableCull()
                context.clearTarget(0f, 0f, 0f, 1f)
                shader.bind()
                if (supported) context.drawer.draw(mesh)
                else assertThrows(IllegalArgumentException::class.java) { context.drawer.draw(mesh) }
            }
        } finally {
            context.endFrame()
        }
        val image = application.captureFrame()
        return listOf(image.argb(image.width / 8, image.height / 2), image.argb(image.width - image.width / 8, image.height / 2))
    }

    private fun mesh(application: Application, lifetime: DriverLifetime, stride: Int, mode: DrawerMode): Mesh {
        val builder = VertexFormat.builder().add(VertexFormatElement.COLOR)
        repeat(stride - Int.SIZE_BYTES) { builder.add(VertexFormatElement.PADDING) }
        val format = builder.build()
        val bytes = VERTICES * stride
        val buffer = lifetime.acquire {
            application.renderContext.device.createBuffer(BufferDescription(bytes.toLong(), setOf(BufferUsage.VERTEX), MemoryUsage.DYNAMIC))
        }
        val source = BufferFactory.Default.allocate(bytes, ByteOrder.LITTLE_ENDIAN)
        try {
            repeat(VERTICES) {
                source.writeInt(WHITE)
                repeat(stride - Int.SIZE_BYTES) { source.writeByte(0) }
            }
            source.position(0)
            buffer.write(source)
        } finally {
            source.freeNativeMemory()
        }
        return Mesh(lifetime.acquire { VertexBufferView(BufferRange(buffer), format, mode, if (mode == DrawerMode.TRIANGLES) 3 else VERTICES) })
    }
}
