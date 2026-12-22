package arc.vk.window

import arc.window.WindowMetrics
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@Suppress("MagicNumber") // Selected and requested pixel sizes deliberately differ.
class SwapchainRequestTest {

    private val metrics = WindowMetrics(800, 600, 1600, 1200)
    private val request = SwapchainRequest(metrics, vsync = true)

    @Test
    fun variableExtentUsesDrawablePixelsNotLogicalWindowUnits() {
        assertEquals(1600, request.width(-1, 1, 4096))
        assertEquals(1200, request.height(-1, 1, 4096))
    }

    @Test
    fun fixedAndClampedExtentsDoNotInvalidateAnUnchangedRequest() {
        assertEquals(1280, request.width(1280, 1, 4096))
        assertEquals(768, request.height(-1, 1, 768))
        assertTrue(request.matches(metrics, true))
        assertTrue(request.matches(metrics.copy(logicalWidth = 1000, focused = false, generation = 5), true))
    }

    @Test
    fun resizeScaleAndVsyncChangesInvalidateTheRequest() {
        assertFalse(request.matches(metrics.copy(framebufferWidth = 1200), true))
        assertFalse(request.matches(metrics.copy(framebufferHeight = 600), true))
        assertFalse(request.matches(metrics, false))
    }
}
