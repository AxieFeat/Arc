package arc.vk

import arc.Application
import arc.ArcObjectProvider
import arc.ArcRuntime
import arc.asset.asRuntimeAsset
import arc.graphics.ColorWriteMask
import arc.graphics.CompareFunction
import arc.graphics.DepthState
import arc.graphics.DrawBuffer
import arc.graphics.DrawerMode
import arc.graphics.PixelRect
import arc.graphics.RenderContext
import arc.graphics.StencilOperation
import arc.graphics.StencilState
import arc.graphics.TextureSampling
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexUsage
import arc.input.KeyCode
import arc.shader.FrameBuffer
import arc.shader.ShaderInstance
import arc.shader.UniformBuffer
import arc.texture.TextureAtlas
import arc.window.FocusEvent
import arc.window.KeyAction
import arc.window.KeyModifiers
import arc.window.KeySymbol
import arc.window.KeyboardEvent
import arc.window.PointerMotion
import arc.window.SurfaceRequest
import arc.window.VulkanWindow
import arc.window.Window
import arc.window.WindowDriver
import arc.window.WindowException
import arc.window.WindowHandler
import arc.window.defaultWindowDriver
import kotlinx.io.files.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import org.junit.jupiter.api.io.TempDir
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE
import java.io.File
import javax.imageio.ImageIO

@Suppress("MagicNumber")
@EnabledIfSystemProperty(named = "arc.vulkan.test", matches = "true")
class VulkanRenderTest {

    @Test
    fun renderAndReadBack(@TempDir directory: File) {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()

        verifySurfaceRollback()
        Vulkan.preload()

        val application = Application.find()
        application.init()
        val instance = VkApplication.instance
        val context = application.renderContext
        val generation = context.resourceGeneration
        try {
            application.window.isHidden = true
            val format = VertexFormat.builder().add(VertexFormatElement.POSITION).add(VertexFormatElement.COLOR).build()
            assertEquals(0, format.getElementOffset(VertexUsage.POSITION))
            assertEquals(VertexFormatElement.POSITION.size, format.getElementOffset(VertexUsage.COLOR))
            assertThrows(IllegalArgumentException::class.java) { context.bindTexture(null, context.capabilities.maxTextureUnits) }

            renderFrames(application)
            verifyScreenshot(application, directory)
            testState(application, directory)
            verifyWindowInput(application)
            verifySurfaceRecovery(application)
        } finally {
            application.close()
        }
        assertNull(instance.validationError)

        application.init()
        val next = VkApplication.instance
        try {
            assertNotEquals(generation, application.renderContext.resourceGeneration)
            assertThrows(IllegalStateException::class.java) { context.beginFrame() }
            application.renderContext.beginFrame()
            application.renderContext.endFrame()
            application.renderContext.releaseSurface()
            application.window.close()
        } finally {
            application.close()
        }
        assertNull(next.validationError)
    }

    private fun verifySurfaceRollback() {
        val driver = FailingSurfaceDriver()
        ArcRuntime.configure {
            window(driver)
            graphics(Vulkan)
        }

        val app = Application.find()
        val failure = assertThrows(WindowException::class.java) { app.init() }
        assertSame(driver.failure, failure)
        assertEquals(1, driver.closes)
        assertNull(checkNotNull(driver.instance).validationError)
        assertEquals(VK_NULL_HANDLE, VkApplication.surface)
        assertThrows(IllegalStateException::class.java) { VkApplication.instance }
        assertThrows(IllegalStateException::class.java) { VkApplication.window }
        assertThrows(IllegalStateException::class.java) { VkApplication.renderContext }
        app.close()
        assertEquals(1, driver.closes)
    }

    private fun verifySurfaceRecovery(application: Application) {
        val context = application.renderContext
        val device = context.resourceGeneration
        val generation = context.surfaceGeneration
        assertTrue(generation > 0L)
        assertNotEquals(VK_NULL_HANDLE, VkApplication.surface)

        context.releaseSurface()
        context.releaseSurface()
        assertEquals(VK_NULL_HANDLE, VkApplication.surface)
        assertThrows(IllegalStateException::class.java) { application.captureFrame() }

        context.beginFrame()
        try {
            assertNotEquals(VK_NULL_HANDLE, VkApplication.surface)
            assertTrue(context.surfaceGeneration > generation)
            assertEquals(device, context.resourceGeneration)
            assertThrows(IllegalStateException::class.java) { context.releaseSurface() }
            context.clearTarget(0f, 1f, 0f, 1f)
        } finally {
            context.endFrame()
        }
        assertEquals(0xFF00FF00.toInt(), application.captureFrame().argb(4, 4))
    }

    private fun verifyWindowInput(application: Application) {
        val window = application.window
        val events = window.events
        val context = application.renderContext
        // The test window is hidden. Simulate focus before injecting gameplay input.
        events.enqueue(FocusEvent(true, events.nextSequence(), System.nanoTime(), window.handle))
        val motion = PointerMotion(12.0, 8.0, events.nextSequence(), System.nanoTime(), window.handle)
        val press = KeyboardEvent(
            KeySymbol.UNKNOWN, KeyCode.KEY_W.id, 0, KeyAction.PRESS, KeyModifiers(), events.nextSequence(), System.nanoTime(), window.handle
        )

        var moves = 0
        events.subscribe {
            if (it === motion) moves++
            false
        }.use {
            events.enqueue(motion)
            events.enqueue(press)
            window.resize(384, 256)
            context.beginFrame()
            assertEquals(1, moves)
            assertTrue(events.gameplayKeyDown(press.physicalCode))
            context.endFrame()

            events.deferAutomaticDelivery().use {
                events.enqueue(press.copy(action = KeyAction.RELEASE, sequence = events.nextSequence()))
                context.beginFrame()
                assertTrue(events.gameplayKeyDown(press.physicalCode))
                events.drain()
                assertFalse(events.gameplayKeyDown(press.physicalCode))
                assertEquals(1, moves)
                context.endFrame()
            }
        }
    }

    private fun renderFrames(application: Application) {
        val context = application.renderContext
        val shader = compile(VERTEX, TEXTURED)
        val blit = compile(BLIT_VERTEX, BLIT_FRAGMENT)
        val ubo = UniformBuffer.of(16)
        ubo.update { repeat(4) { writeFloat(1f) } }
        shader.uploadUniformBuffer("Colors", ubo)
        val texture = TextureAtlas.raw(byteArrayOf(-1, -1, -1, -1), 1, 1)
        val overlay = context.createRgbaTexture(1, 1, byteArrayOf(0, -1, 0, -1))
        val sampler = context.createSampler(TextureSampling.NEAREST)
        val target = FrameBuffer.create(32, 32, true)

        repeat(6) { index ->
            if (index == 2) {
                application.window.isVsync = false
                application.window.resize(360, 240)
                target.resize(64, 64)
            }
            context.beginFrame()
            context.clearTarget(0f, 0f, 0f, 1f, depth = true, stencil = true)
            context.beginScopedPass().use {
                target.bind(true)
                context.clearTarget(1f, 0f, 0f, 1f, depth = true, stencil = true)
                context.setScissor(PixelRect(0, 0, target.width, target.height / 2))
                context.setColorWrite(ColorWriteMask(red = false))
                context.clearTarget(0f, 1f, 0f, 1f)
                context.setColorWrite(ColorWriteMask.ALL)
                context.setScissor(null)
                shader.bind()
                context.bindTexture(texture)
                context.bindTexture(overlay, 1)
                context.bindSampler(sampler, 1)
                shader.setUniform("overlay", 1)
                shader.setUniform("intensity", 1f)
                context.enableCull()
                drawTriangle(context)
                target.unbind()
            }

            blit.bind()
            target.render(application.window.width, application.window.height)
            context.endFrame()
        }

        target.cleanup()
        sampler.cleanup()
        texture.cleanup()
        overlay.cleanup()
        ubo.cleanup()
        blit.cleanup()
        shader.cleanup()
    }

    private fun drawTriangle(context: RenderContext) {
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        DrawBuffer.of(DrawerMode.TRIANGLES, format).use { vertices ->
            vertices.addVertex(-0.75f, -0.75f, -0.5f)
            vertices.addVertex(0.75f, -0.75f, -0.5f)
            vertices.addVertex(0f, 0.75f, -0.5f)
            vertices.buildArray().use { buffer ->
                context.drawer.draw(buffer)
                buffer.write(vertices.byteBuffer, 3)
            }
        }
    }

    private fun verifyScreenshot(application: Application, directory: File) {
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
    }

    private fun testState(application: Application, directory: File) {
        val context = application.renderContext
        val limit = VkApplication.physicalDevice.limits.maxPushConstantsSize()
        val padding = (0..limit / 64).joinToString("\n") { "uniform mat4 padding$it;" }
        val shader = compile(VERTEX, """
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
        drawTriangle(context)

        context.setColorWrite(ColorWriteMask.ALL)
        context.setScissor(null)
        context.setDepth(DepthState(testEnabled = true, writeEnabled = true))
        context.setStencil(StencilState(enabled = true, reference = 1, comparison = CompareFunction.EQUAL))
        shader.setUniform("red", 1f)
        drawTriangle(context)

        // Equal depth must fail. The preceding draw must retain its own uniform slice.
        shader.setUniform("red", 0f)
        drawTriangle(context)
        outer.close()
        shader.cleanup()
        context.endFrame()

        val name = "state.png"
        application.screenshot(Path(directory.absolutePath), name)
        val image = ImageIO.read(File(directory, name))
        assertEquals(0xFFFF00FF.toInt(), image.getRGB(image.width / 2 - 8, image.height / 2))
        assertEquals(0xFF000000.toInt(), image.getRGB(image.width / 2 + 8, image.height / 2))
    }

    private fun compile(vertex: String, fragment: String): ShaderInstance {
        return ShaderInstance.of(vertex.trimIndent().asRuntimeAsset(), fragment.trimIndent().asRuntimeAsset()).also {
            it.compileShaders()
        }
    }

    // Keep the native window and instance real. Fail at the handoff between the two drivers.
    private class FailingSurfaceDriver : WindowDriver {

        override val id = "fault"
        val failure = WindowException("Injected surface failure")
        var instance: VulkanInstance? = null
        var closes = 0

        override fun factory(request: SurfaceRequest): Window.Factory? {
            val factory = defaultWindowDriver("glfw").factory(request) ?: return null
            return object : Window.Factory {

                override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
                    val window = factory.create(name, handler, width, height, isResizable) as VulkanWindow
                    return object : VulkanWindow by window {

                        override fun createSurface(instance: Long): Long {
                            val owner = VkApplication.instance
                            assertEquals(owner.vkInstance.address(), instance)
                            this@FailingSurfaceDriver.instance = owner
                            throw failure
                        }

                        override fun close() {
                            window.close()
                            closes++
                        }
                    }
                }
            }
        }
    }

    companion object {

        private const val VERTEX = """
            #version 410
            layout(location = 0) in vec3 position;
            uniform mat4 modelMatrix;
            void main() { gl_Position = modelMatrix * vec4(position, 1.0); }
        """

        private const val TEXTURED = """
            #version 410
            uniform sampler2D image;
            uniform sampler2D overlay;
            uniform Colors { vec4 tint; };
            uniform float intensity;
            out vec4 color;
            void main() {
                color = texture(image, vec2(0.5)) * tint * intensity;
                color.r -= texture(overlay, vec2(0.5)).r;
            }
        """

        private const val BLIT_VERTEX = """
            in vec3 position;
            in vec2 uv;
            out vec2 coord;
            void main() { coord = uv; gl_Position = vec4(position, 1.0); }
        """

        private const val BLIT_FRAGMENT = """
            in vec2 coord;
            uniform sampler2D image;
            out vec4 color;
            void main() { color = texture(image, coord); }
        """
    }
}
