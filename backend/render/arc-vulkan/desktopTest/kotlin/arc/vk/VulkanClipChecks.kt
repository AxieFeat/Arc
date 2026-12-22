package arc.vk

import arc.Application
import arc.DriverLifetime
import arc.graphics.PixelRect
import org.junit.jupiter.api.Assertions.assertEquals

/** Partial and oversized lower-left scissors clip draws and native clears to the same target. */
internal object VulkanClipChecks {

    private const val RED = 0xFFFF0000.toInt()
    private const val GREEN = 0xFF00FF00.toInt()
    private const val BLUE = 0xFF0000FF.toInt()
    private const val VERTEX = "layout(location = 0) in vec3 position; void main() { gl_Position = vec4(position, 1); }"
    private const val FRAGMENT = "out vec4 color; void main() { color = vec4(1, 0, 0, 1); }"

    fun verify(application: Application) {
        val context = application.renderContext
        val width = application.window.metrics.framebufferWidth
        val height = application.window.metrics.framebufferHeight
        DriverLifetime().use { lifetime ->
            val shader = lifetime.acquire { VulkanDrawChecks.compile(VERTEX, FRAGMENT) }
            val triangle = lifetime.acquire { VulkanDrawChecks.fullscreenTriangle() }
            context.beginFrame()
            try {
                context.beginScopedPass().use {
                    context.disableDepthTest()
                    context.disableCull()
                    context.setScissor(PixelRect(-width, -height, width * 3, height * 3))
                    context.clearTarget(0f, 0f, 1f, 1f)
                    shader.bind()
                    context.setScissor(PixelRect(-width / 4, 0, 3 * width / 4, height))
                    context.drawer.draw(triangle)
                    context.setScissor(PixelRect(width / 4, height / 4, width / 2, height / 2))
                    context.clearTarget(0f, 1f, 0f, 1f)
                    context.setScissor(PixelRect(width / 2, height / 2, Int.MAX_VALUE, Int.MAX_VALUE))
                    context.drawer.draw(triangle)
                    context.setScissor(PixelRect(Int.MAX_VALUE, 0, Int.MAX_VALUE, height))
                    context.clearTarget(1f, 0f, 1f, 1f)
                    context.setScissor(PixelRect(0, height, width, 0))
                    context.drawer.draw(triangle)
                }
            } finally {
                context.endFrame()
            }
        }
        val image = application.captureFrame()
        repeat(4) { row ->
            repeat(4) { column ->
                val expected = when {
                    column >= 2 && row >= 2 -> RED
                    column in 1..2 && row in 1..2 -> GREEN
                    column < 2 -> RED
                    else -> BLUE
                }
                assertEquals(expected, image.argb((2 * column + 1) * width / 8, image.height - 1 - (2 * row + 1) * height / 8))
            }
        }
    }
}
