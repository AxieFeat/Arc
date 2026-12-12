package arc.vk.window

import arc.vk.VkApplication
import arc.vk.util.VkUtils.vkCheck
import arc.window.Window
import arc.window.WindowHandler
import arc.window.glfw.AbstractGlfwWindow
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.glfw.GLFW.GLFW_CLIENT_API
import org.lwjgl.glfw.GLFW.GLFW_NO_API
import org.lwjgl.glfw.GLFW.glfwWindowHint
import org.lwjgl.glfw.GLFWVulkan
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRSurface.vkDestroySurfaceKHR
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE

internal class GlfwVkWindow(
    name: String,
    handler: WindowHandler,
    width: Int,
    height: Int,
    isResizable: Boolean
) : AbstractGlfwWindow(name, handler, width, height, isResizable) {

    override val logger: KLogger = KotlinLogging.logger {}

    // Vsync is selected by the swapchain present mode.
    override var isVsync = true

    var surface = VK_NULL_HANDLE
        private set

    init {
        glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API)
    }

    override fun create() {
        super.create()

        MemoryStack.stackPush().use { stack ->
            val result = stack.mallocLong(1)
            vkCheck(
                GLFWVulkan.glfwCreateWindowSurface(VkApplication.instance.vkInstance, handle, null, result),
                "Create window surface"
            )
            surface = result[0]
        }
    }

    override fun close() {
        // The application owns the swapchain and must release it before the surface.
        if (surface != VK_NULL_HANDLE && VkApplication.window === this) {
            VkApplication.close()
        } else {
            destroy()
        }
    }

    fun destroy() {
        if (surface != VK_NULL_HANDLE) {
            vkDestroySurfaceKHR(VkApplication.instance.vkInstance, surface, null)
            surface = VK_NULL_HANDLE
        }
        super.close()
    }

    object Factory : Window.Factory {

        override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
            return GlfwVkWindow(name, handler, width, height, isResizable)
        }
    }
}
