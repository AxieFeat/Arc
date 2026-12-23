package arc.window.glfw

import arc.window.VulkanWindow
import arc.window.Window
import arc.window.WindowException
import arc.window.WindowHandler
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.glfw.GLFW.GLFW_CLIENT_API
import org.lwjgl.glfw.GLFW.GLFW_NO_API
import org.lwjgl.glfw.GLFW.glfwWindowHint
import org.lwjgl.glfw.GLFWVulkan
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil

internal class GlfwVkWindow(
    name: String,
    handler: WindowHandler,
    width: Int,
    height: Int,
    isResizable: Boolean
) : AbstractGlfwWindow(name, handler, width, height, isResizable), VulkanWindow {

    override val logger: KLogger = KotlinLogging.logger {}

    // Vsync is selected by the swapchain present mode.
    override var isVsync = true

    override fun configureWindow() {
        glfwWindowHint(GLFW_CLIENT_API, GLFW_NO_API)
    }

    override fun requiredInstanceExtensions(): List<String> {
        if (!GLFWVulkan.glfwVulkanSupported()) throw WindowException("Vulkan is not supported by GLFW")

        val extensions = GLFWVulkan.glfwGetRequiredInstanceExtensions()
            ?: throw WindowException("GLFW couldn't find the platform surface extensions")
        return List(extensions.remaining()) { extensions.getStringUTF8(extensions.position() + it) }
    }

    override fun createSurface(instance: Long): Long {
        check(handle != MemoryUtil.NULL) { "Window is not initialized" }
        require(instance != MemoryUtil.NULL) { "Vulkan instance is not initialized" }
        MemoryStack.stackPush().use { stack ->
            val surface = stack.mallocLong(1)
            val result = GLFWVulkan.nglfwCreateWindowSurface(instance, handle, MemoryUtil.NULL, MemoryUtil.memAddress(surface))
            if (result != 0) throw WindowException("GLFW failed to create a Vulkan surface (VkResult $result)")
            return surface[0]
        }
    }

    object Factory : Window.Factory {

        override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
            return GlfwVkWindow(name, handler, width, height, isResizable)
        }
    }
}
