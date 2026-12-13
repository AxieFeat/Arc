package arc.vk

import arc.Application
import arc.ApplicationBackend
import arc.DriverApplication
import arc.DriverLifetime
import arc.graphics.RgbaImage
import arc.vk.device.VulkanDevice
import arc.vk.device.VulkanPhysicalDevice
import arc.vk.graphics.VkRenderContext
import arc.window.VulkanWindow
import arc.window.WindowException
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.vulkan.KHRSurface.vkDestroySurfaceKHR
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE

internal object VkApplication : DriverApplication<VulkanWindow>(VulkanWindow::class) {

    override val logger: KLogger = KotlinLogging.logger {}

    override val backend: ApplicationBackend = VkApplicationBackend

    private var _instance: VulkanInstance? = null
    private var _device: VulkanDevice? = null
    private var _renderContext: VkRenderContext? = null
    private var generation = 0L

    override val renderContext: VkRenderContext
        get() = checkNotNull(_renderContext) { "Render context is not initialized yet" }

    val instance: VulkanInstance
        get() = checkNotNull(_instance) { "Vulkan instance is not initialized yet" }
    val physicalDevice: VulkanPhysicalDevice
        get() = checkNotNull(_device).physical

    var surface = VK_NULL_HANDLE
        private set

    override fun initialize(lifetime: DriverLifetime) {
        val extensions = try {
            window.requiredInstanceExtensions()
        } catch (failure: WindowException) {
            throw VulkanUnavailableException("Vulkan support check failed: ${failure.message}", failure)
        }

        val instance = VulkanInstance(extensions, java.lang.Boolean.getBoolean("arc.vulkan.validation"))
        _instance = instance
        lifetime.defer {
            try {
                instance.cleanup()
            } finally {
                _instance = null
            }
        }

        // A restored surface can replace the original one during the device lifetime.
        createSurface()
        lifetime.defer { destroySurface() }

        val device = VulkanDevice(VulkanPhysicalDevice.select(instance, surface))
        _device = device
        lifetime.defer {
            try {
                device.cleanup()
            } finally {
                _device = null
            }
        }

        val context = VkRenderContext(device, ++generation)
        _renderContext = context
        lifetime.defer {
            try {
                context.cleanup()
            } finally {
                _renderContext = null
            }
        }
        context.initialize()
    }

    fun createSurface() {
        check(surface == VK_NULL_HANDLE) { "A window surface already exists" }
        surface = window.createSurface(instance.vkInstance.address())
        check(surface != VK_NULL_HANDLE) { "The window driver returned a null Vulkan surface" }
    }

    fun destroySurface() {
        if (surface == VK_NULL_HANDLE) return
        try {
            vkDestroySurfaceKHR(instance.vkInstance, surface, null)
        } finally {
            surface = VK_NULL_HANDLE
        }
    }

    override fun captureFrame(): RgbaImage {
        var image: RgbaImage? = null
        renderContext.readPixels { width, height, pixels ->
            image = copyFrame(width, height, pixels)
        }
        return checkNotNull(image) { "Frame readback did not return pixels" }
    }

    internal object Provider : Application.Provider {

        override fun provide(): Application {
            return VkApplication
        }
    }
}
