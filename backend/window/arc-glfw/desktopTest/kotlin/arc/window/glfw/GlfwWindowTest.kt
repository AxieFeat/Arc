package arc.window.glfw

import arc.window.ContextWindow
import arc.window.FocusEvent
import arc.window.MetricsEvent
import arc.window.WindowHandler
import io.github.oshai.kotlinlogging.KotlinLogging
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lwjgl.glfw.GLFW
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

class GlfwWindowTest {

    @BeforeEach
    fun selectHeadlessPlatform() {
        GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_PLATFORM_NULL)
    }

    @AfterEach
    fun restorePlatformSelection() {
        GLFW.glfwInitHint(GLFW.GLFW_PLATFORM, GLFW.GLFW_ANY_PLATFORM)
    }

    @Test
    fun reportsRealInitialFocusAndOneRevisionPerResize() {
        val window = TestWindow()
        var lastFocus: Boolean? = null
        val revisions = mutableListOf<Long>()
        val sizes = mutableListOf<Int>()
        window.events.subscribe {
            when (it) {
                is FocusEvent -> lastFocus = it.focused
                is MetricsEvent -> revisions.add(it.metrics.generation)
            }
            false
        }
        window.handler = object : WindowHandler {

            override fun resize(width: Int, height: Int) {
                sizes.add(width)
            }
        }
        try {
            window.isHidden = true
            window.create()
            window.pollEvents()
            assertFalse(window.isFocus)
            assertFalse(window.metrics.focused)
            assertFalse(window.events.focused)
            assertEquals(false, lastFocus)

            window.resize(64, 32)
            window.resize(64, 32)
            window.pollEvents()
            assertEquals(listOf(64), sizes)
            assertEquals(listOf(1L, 2L), revisions)
            assertEquals(64, window.metrics.framebufferWidth)
            assertEquals(32, window.metrics.logicalHeight)
        } finally {
            window.close()
        }
    }

    @Test
    fun dispatchesLegacyHandlersOutsideNativeCallbacks() {
        val first = TestWindow()
        val second = TestWindow()
        try {
            first.create()
            second.create()
            first.handler = object : WindowHandler {

                override fun resize(width: Int, height: Int) {
                    first.close()
                }
            }
            // Null platform changes size synchronously. Do not call user code on the native stack.
            GLFW.glfwSetWindowSize(first.handle, 64, 64)
            assertFalse(first.shouldClose())
            assertFalse(first.prepareFrame())
            assertFalse(first.prepareFrame())
            assertTrue(first.shouldClose())
            assertFalse(second.shouldClose())
            second.pollEvents()
        } finally {
            first.close()
            second.close()
        }
    }

    @Test
    fun releasesNativeWindowEvenIfAnOwnerFailsToClose() {
        val window = TestWindow()
        try {
            window.create()
            val calls = mutableListOf<String>()
            window.events.onClose {
                calls.add("owners")
                error("Failed to detach")
            }
            window.onDetach = {
                assertTrue(window.handle != 0L)
                calls.add("context")
            }
            val other = FutureTask { runCatching(window::close).exceptionOrNull() }
            Thread(other).start()
            assertTrue(other.get(3, TimeUnit.SECONDS) is IllegalStateException)
            assertTrue(calls.isEmpty())
            assertThrows(IllegalStateException::class.java, window::close)
            assertEquals(listOf("owners", "context"), calls)
            assertEquals(0L, window.handle)
            assertTrue(window.shouldClose())
        } finally {
            window.close()
        }
    }

    private class TestWindow : AbstractGlfwWindow("test", object : WindowHandler {}, 32, 32, true), ContextWindow {

        override val logger = KotlinLogging.logger {}
        override var isVsync = false
        var onDetach: () -> Unit = {}

        override fun configureWindow() {
            GLFW.glfwWindowHint(GLFW.GLFW_CLIENT_API, GLFW.GLFW_NO_API)
        }

        override fun detachContext() {
            onDetach()
        }

        override fun swapBuffers() = Unit
    }
}
