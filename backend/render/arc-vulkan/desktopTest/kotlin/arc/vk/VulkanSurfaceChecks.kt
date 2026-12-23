package arc.vk

import arc.Application
import arc.ArcRuntime
import arc.input.KeyCode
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
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE

@Suppress("MagicNumber") // Offsets and colors are part of the expected test image.
internal object VulkanSurfaceChecks {

    fun verifySurfaceRollback(delegate: WindowDriver) {
        val driver = FailingSurfaceDriver(delegate)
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

    fun verifySurfaceRecovery(application: Application) {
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

    fun verifyWindowInput(application: Application) {
        val window = application.window
        val events = window.events
        val context = application.renderContext
        val windowId = 1L

        // The test window is hidden. Simulate focus before injecting gameplay input.
        events.enqueue(FocusEvent(true, events.nextSequence(), System.nanoTime(), windowId))
        val motion = PointerMotion(12.0, 8.0, events.nextSequence(), System.nanoTime(), windowId)
        val press = KeyboardEvent(
            KeySymbol.UNKNOWN, KeyCode.KEY_W.id, 0, KeyAction.PRESS, KeyModifiers(), events.nextSequence(), System.nanoTime(), windowId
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

    // Keep the native window and instance real. Fail at the handoff between the two drivers.
    private class FailingSurfaceDriver(private val delegate: WindowDriver) : WindowDriver {

        override val id = "fault"
        val failure = WindowException("Injected surface failure")
        var instance: VulkanInstance? = null
        var closes = 0

        override fun factory(request: SurfaceRequest): Window.Factory? {
            val factory = delegate.factory(request) ?: return null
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
}
