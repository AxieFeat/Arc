package arc.window

/**
 * Window adapter for a Vulkan instance. The graphics driver owns the returned surface and
 * destroys it before closing this window. A surface can be rebuilt for the same window.
 */
interface VulkanWindow : Window {

    fun requiredInstanceExtensions(): List<String>

    /**
     * [instance] is the address of the live Vulkan instance.
     *
     * @param instance Vulkan instance that will own the surface.
     *
     * @return Native handle of the window surface.
     */
    fun createSurface(instance: Long): Long
}
