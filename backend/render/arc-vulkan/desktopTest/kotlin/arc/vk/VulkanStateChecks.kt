package arc.vk

import arc.Application
import arc.graphics.ColorWriteMask
import arc.graphics.CompareFunction
import arc.graphics.DepthState
import arc.graphics.PixelRect
import arc.graphics.StencilOperation
import arc.graphics.StencilState
import kotlinx.io.files.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import java.io.File
import javax.imageio.ImageIO

@Suppress("MagicNumber") // Offsets and colors are part of the expected test image.
internal object VulkanStateChecks {

    fun verifyScreenshot(application: Application, directory: File) {
        val output = Path(directory.absolutePath)
        val name = "result.png"
        application.screenshot(output, name)
        assertThrows(IllegalStateException::class.java) { application.screenshot(output, name) }

        val image = ImageIO.read(File(directory, name))
        assertEquals(application.window.width, image.width)
        assertEquals(application.window.height, image.height)
        assertEquals(0xFFFF0000.toInt(), image.getRGB(4, 4))
        assertEquals(0xFFFFFF00.toInt(), image.getRGB(4, image.height - 5))
        assertEquals(0xFFFFFFFF.toInt(), image.getRGB(image.width / 2, image.height / 2))
        VulkanCompletionChecks.verify(application)
    }

    fun testState(application: Application, directory: File) {
        val context = application.renderContext
        val limit = VkApplication.physicalDevice.limits.maxPushConstantsSize()
        val padding = (0..limit / 64).joinToString("\n") { "uniform mat4 padding$it;" }
        val shader = VulkanDrawChecks.compile(VulkanDrawChecks.VERTEX, """
            $padding
            uniform float red;
            out vec4 color;
            void main() { color = vec4(red, 0, 1, 1); }
        """)

        context.beginFrame()
        context.clearTarget(0f, 0f, 0f, 1f, depth = true, stencil = true)
        val outer = context.beginScopedPass()
        val inner = context.beginScopedPass()
        assertThrows(IllegalStateException::class.java) { outer.close() }
        inner.close()

        shader.bind()
        context.setScissor(PixelRect(0, 0, application.window.width / 2, application.window.height))
        context.setStencil(StencilState(enabled = true, reference = 1, pass = StencilOperation.REPLACE))
        context.setColorWrite(ColorWriteMask.NONE)
        VulkanDrawChecks.drawTriangle(context)

        context.setColorWrite(ColorWriteMask.ALL)
        context.setScissor(null)
        context.setDepth(DepthState(testEnabled = true, writeEnabled = true))
        context.setStencil(StencilState(enabled = true, reference = 1, comparison = CompareFunction.EQUAL))
        shader.setUniform("red", 1f)
        VulkanDrawChecks.drawTriangle(context)

        // Equal depth must fail. The preceding draw must retain its own uniform slice.
        shader.setUniform("red", 0f)
        VulkanDrawChecks.drawTriangle(context)
        outer.close()
        shader.cleanup()
        context.endFrame()

        val name = "state.png"
        application.screenshot(Path(directory.absolutePath), name)
        val image = ImageIO.read(File(directory, name))
        assertEquals(0xFFFF00FF.toInt(), image.getRGB(image.width / 2 - 8, image.height / 2))
        assertEquals(0xFF000000.toInt(), image.getRGB(image.width / 2 + 8, image.height / 2))
    }
}
