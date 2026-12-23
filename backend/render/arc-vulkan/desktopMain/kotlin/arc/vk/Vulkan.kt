package arc.vk

import arc.ArcRuntime
import arc.graphics.GraphicsDriver
import arc.util.provider.ObjectProvider
import arc.window.VulkanSurfaceRequest
import arc.window.defaultWindowDriver

/**
 * Vulkan graphics driver for windows that can create a presentation surface.
 */
object Vulkan : GraphicsDriver {

    override val id = "vulkan"
    override val surface = VulkanSurfaceRequest

    override fun register(provider: ObjectProvider) {
        VkFactoryProvider.bootstrap(provider)
    }

    /**
     * Select GLFW and Vulkan with the default window settings.
     */
    @JvmStatic
    fun preload() {
        ArcRuntime.configure {
            window(defaultWindowDriver("glfw"))
            graphics(Vulkan)
        }
    }
}
