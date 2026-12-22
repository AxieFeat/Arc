package arc.vk.window

import arc.window.WindowMetrics

/** The window request is stable even when the surface chooses or clamps the actual image extent. */
internal class SwapchainRequest(private val metrics: WindowMetrics, val vsync: Boolean) {

    fun matches(current: WindowMetrics, vsync: Boolean): Boolean {
        return this.vsync == vsync && metrics.framebufferWidth == current.framebufferWidth && metrics.framebufferHeight == current.framebufferHeight
    }

    fun width(current: Int, minimum: Int, maximum: Int) = extent(current, metrics.framebufferWidth, minimum, maximum)

    fun height(current: Int, minimum: Int, maximum: Int) = extent(current, metrics.framebufferHeight, minimum, maximum)

    private fun extent(current: Int, requested: Int, minimum: Int, maximum: Int): Int {
        // UINT32_MAX means the application chooses an extent within the reported range.
        return if (current == -1) requested.coerceIn(minimum, maximum) else current
    }
}
