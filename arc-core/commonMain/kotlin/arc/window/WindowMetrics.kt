package arc.window

/**
 * Window geometry sampled by the host.
 *
 * @property logicalWidth Width in cursor/window units.
 * @property logicalHeight Height in cursor/window units.
 * @property framebufferWidth Width of the drawable framebuffer in pixels.
 * @property framebufferHeight Height of the drawable framebuffer in pixels.
 * @property scaleX Horizontal content scale reported by the host.
 * @property scaleY Vertical content scale reported by the host.
 * @property focused Whether the window accepts keyboard input.
 * @property minimized Whether the host has minimized the window.
 * @property generation Monotonic geometry revision.
 * @property safeArea Insets occupied by system UI.
 */
data class WindowMetrics(
    val logicalWidth: Int,
    val logicalHeight: Int,
    val framebufferWidth: Int,
    val framebufferHeight: Int,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val focused: Boolean = true,
    val minimized: Boolean = false,
    val generation: Long = 0,
    val safeArea: SafeArea = SafeArea()
) {

    /**
     * Hidden offscreen windows may still have a valid framebuffer.
     */
    val drawable get() = !minimized && framebufferWidth > 0 && framebufferHeight > 0
}
