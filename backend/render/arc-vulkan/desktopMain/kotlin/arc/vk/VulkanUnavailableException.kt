package arc.vk

/**
 * The host has no compatible Vulkan driver, presentation support or physical device.
 */
class VulkanUnavailableException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)
