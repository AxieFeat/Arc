package arc.vk

import arc.AbstractApplication
import arc.Application
import arc.ApplicationBackend
import arc.vk.device.VulkanDevice
import arc.vk.device.VulkanPhysicalDevice
import arc.vk.graphics.VkRenderContext
import arc.vk.window.GlfwVkWindow
import arc.window.EmptyWindowHandler
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.io.files.Path

internal object VkApplication : AbstractApplication() {

    override val logger: KLogger = KotlinLogging.logger {}

    override val backend: ApplicationBackend = VkApplicationBackend

    private var _window: GlfwVkWindow? = null
    private var _instance: VulkanInstance? = null
    private var _device: VulkanDevice? = null
    private var _renderContext: VkRenderContext? = null
    private var generation = 0L

    override val window: GlfwVkWindow
        get() = checkNotNull(_window) { "Window is not initialized yet" }
    override val renderContext: VkRenderContext
        get() = checkNotNull(_renderContext) { "Render context is not initialized yet" }

    val instance: VulkanInstance
        get() = checkNotNull(_instance) { "Vulkan instance is not initialized yet" }
    val physicalDevice: VulkanPhysicalDevice
        get() = checkNotNull(_device).physical

    override fun init() {
        check(_window == null) { "Vulkan application is already initialized" }
        super.init()

        try {
            _window = GlfwVkWindow(
                name = "",
                handler = EmptyWindowHandler,
                width = 720,
                height = 420,
                isResizable = true
            )

            _instance = VulkanInstance(java.lang.Boolean.getBoolean("arc.vulkan.validation"))
            window.create()

            val device = VulkanDevice(VulkanPhysicalDevice.select(instance, window.surface))
            _device = device
            _renderContext = VkRenderContext(device, ++generation)
            renderContext.initialize()

            printStartedMessage()
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    override fun screenshot(folder: Path, name: String) {
        renderContext.readPixels { width, height, pixels ->
            saveScreenshot(folder, name, width, height, pixels)
        }
    }

    override fun close() {
        _renderContext?.cleanup()
        _renderContext = null
        _device?.cleanup()
        _device = null
        _window?.destroy()
        _window = null
        _instance?.cleanup()
        _instance = null
    }

    internal object Provider : Application.Provider {

        override fun provide(): Application {
            return VkApplication
        }
    }
}
