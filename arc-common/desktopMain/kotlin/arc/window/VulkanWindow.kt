package arc.window

/**
 * Window adapter for a Vulkan instance. The graphics driver owns the returned surface and
 * destroys it before closing this window. A surface can be rebuilt for the same window.
 */
interface VulkanWindow : Window {

    fun requiredInstanceExtensions(): List<String>

    /**
     * [instance] is the address of the live Vulkan instance.
     */
    fun createSurface(instance: Long): Long

    fun waitEvents(timeout: Double)
}

data object VulkanSurfaceRequest : SurfaceRequest
