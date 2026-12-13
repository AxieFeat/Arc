package arc.window.sdl

import arc.DriverLifetime
import arc.window.VulkanWindow
import arc.window.Window
import arc.window.WindowHandler
import org.lwjgl.sdl.SDLVideo
import org.lwjgl.sdl.SDLVulkan
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil

internal class SdlVkWindow(
    name: String,
    handler: WindowHandler,
    width: Int,
    height: Int,
    isResizable: Boolean
) : SdlWindow(name, handler, width, height, isResizable), VulkanWindow {

    override var isVsync = true

    override fun configureWindow() = SDLVideo.SDL_WINDOW_VULKAN

    override fun attachContext(lifetime: DriverLifetime) = Unit

    override fun requiredInstanceExtensions(): List<String> {
        val extensions = SDLVulkan.SDL_Vulkan_GetInstanceExtensions()
        checkSdl(extensions != null, "SDL_Vulkan_GetInstanceExtensions")
        requireNotNull(extensions)
        return List(extensions.remaining()) { extensions.getStringUTF8(extensions.position() + it) }
    }

    override fun createSurface(instance: Long): Long {
        check(handle != MemoryUtil.NULL) { "Window is not initialized" }
        require(instance != MemoryUtil.NULL) { "Vulkan instance is not initialized" }

        MemoryStack.stackPush().use { stack ->
            val surface = stack.mallocLong(1)
            val success = SDLVulkan.nSDL_Vulkan_CreateSurface(handle, instance, MemoryUtil.NULL, MemoryUtil.memAddress(surface))
            checkSdl(success, "SDL_Vulkan_CreateSurface")
            return surface[0]
        }
    }

    object Factory : Window.Factory {

        override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
            return SdlVkWindow(name, handler, width, height, isResizable)
        }
    }
}
