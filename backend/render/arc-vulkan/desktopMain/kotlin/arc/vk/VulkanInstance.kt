package arc.vk

import arc.util.pattern.Cleanable
import arc.vk.util.VkUtils.vkCheck
import arc.window.WindowException
import org.lwjgl.PointerBuffer
import org.lwjgl.glfw.GLFWVulkan
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT
import org.lwjgl.vulkan.EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_SEVERITY_WARNING_BIT_EXT
import org.lwjgl.vulkan.EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_TYPE_GENERAL_BIT_EXT
import org.lwjgl.vulkan.EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_TYPE_PERFORMANCE_BIT_EXT
import org.lwjgl.vulkan.EXTDebugUtils.VK_DEBUG_UTILS_MESSAGE_TYPE_VALIDATION_BIT_EXT
import org.lwjgl.vulkan.EXTDebugUtils.VK_EXT_DEBUG_UTILS_EXTENSION_NAME
import org.lwjgl.vulkan.EXTDebugUtils.vkCreateDebugUtilsMessengerEXT
import org.lwjgl.vulkan.EXTDebugUtils.vkDestroyDebugUtilsMessengerEXT
import org.lwjgl.vulkan.KHRPortabilityEnumeration.VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR
import org.lwjgl.vulkan.KHRPortabilityEnumeration.VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME
import org.lwjgl.vulkan.VK10.VK_FALSE
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE
import org.lwjgl.vulkan.VK10.vkCreateInstance
import org.lwjgl.vulkan.VK10.vkDestroyInstance
import org.lwjgl.vulkan.VK10.vkEnumerateInstanceExtensionProperties
import org.lwjgl.vulkan.VK11.VK_API_VERSION_1_1
import org.lwjgl.vulkan.VkApplicationInfo
import org.lwjgl.vulkan.VkDebugUtilsMessengerCallbackDataEXT
import org.lwjgl.vulkan.VkDebugUtilsMessengerCallbackEXT
import org.lwjgl.vulkan.VkDebugUtilsMessengerCreateInfoEXT
import org.lwjgl.vulkan.VkExtensionProperties
import org.lwjgl.vulkan.VkInstance
import org.lwjgl.vulkan.VkInstanceCreateInfo

internal class VulkanInstance(validate: Boolean) : Cleanable {

    val vkInstance: VkInstance
    @Volatile
    var validationError: String? = null
        private set

    private var messenger = VK_NULL_HANDLE
    private var callback: VkDebugUtilsMessengerCallbackEXT? = null

    init {
        MemoryStack.stackPush().use { stack ->
            val glfw = requiredExtensions()

            val count = stack.ints(0)
            vkCheck(vkEnumerateInstanceExtensionProperties(null as String?, count, null), "Count instance extensions")
            val extensions = VkExtensionProperties.calloc(count[0], stack)
            vkCheck(vkEnumerateInstanceExtensionProperties(null as String?, count, extensions), "Get instance extensions")

            val required = stack.mallocPointer(glfw.remaining() + 2).put(glfw)
            val info = VkInstanceCreateInfo.calloc(stack).`sType$Default`()
            if (extensions.any { it.extensionNameString() == VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME }) {
                required.put(stack.UTF8(VK_KHR_PORTABILITY_ENUMERATION_EXTENSION_NAME))
                info.flags(VK_INSTANCE_CREATE_ENUMERATE_PORTABILITY_BIT_KHR)
            }

            if (validate) {
                required.put(stack.UTF8(VK_EXT_DEBUG_UTILS_EXTENSION_NAME))
                info.ppEnabledLayerNames(stack.pointers(stack.UTF8("VK_LAYER_KHRONOS_validation")))
            }

            val name = stack.UTF8("Arc")
            val app = VkApplicationInfo.calloc(stack).`sType$Default`()
                .pApplicationName(name)
                .pEngineName(name)
                .apiVersion(VK_API_VERSION_1_1)

            info.pApplicationInfo(app).ppEnabledExtensionNames(required.flip())
            val result = stack.mallocPointer(1)
            vkCheck(vkCreateInstance(info, null, result), "Create Vulkan 1.1 instance")
            vkInstance = VkInstance(result[0], info)

            if (validate) {
                try {
                    createMessenger(stack)
                } catch (failure: Throwable) {
                    cleanup()
                    throw failure
                }
            }
        }
    }

    private fun requiredExtensions(): PointerBuffer {
        try {
            if (!GLFWVulkan.glfwVulkanSupported()) {
                throw VulkanUnavailableException("Vulkan is not supported by GLFW")
            }

            return GLFWVulkan.glfwGetRequiredInstanceExtensions()
                ?: throw VulkanUnavailableException("GLFW couldn't find the platform surface extensions")
        } catch (failure: WindowException) {
            // GLFW can invoke the window error callback instead of returning false.
            throw VulkanUnavailableException("Vulkan support check failed: ${failure.message}", failure)
        }
    }

    private fun createMessenger(stack: MemoryStack) {
        callback = VkDebugUtilsMessengerCallbackEXT.create { severity, _, address, _ ->
            val data = VkDebugUtilsMessengerCallbackDataEXT.create(address)
            val message = data.pMessageString()
            if (severity == VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT) validationError = message
            System.err.println(message)
            VK_FALSE
        }

        val info = VkDebugUtilsMessengerCreateInfoEXT.calloc(stack).`sType$Default`()
            .messageSeverity(VK_DEBUG_UTILS_MESSAGE_SEVERITY_ERROR_BIT_EXT or VK_DEBUG_UTILS_MESSAGE_SEVERITY_WARNING_BIT_EXT)
            .messageType(
                VK_DEBUG_UTILS_MESSAGE_TYPE_GENERAL_BIT_EXT or VK_DEBUG_UTILS_MESSAGE_TYPE_VALIDATION_BIT_EXT or
                        VK_DEBUG_UTILS_MESSAGE_TYPE_PERFORMANCE_BIT_EXT
            )
            .pfnUserCallback(callback!!)

        val result = stack.mallocLong(1)
        vkCheck(vkCreateDebugUtilsMessengerEXT(vkInstance, info, null, result), "Create debug messenger")
        messenger = result[0]
    }

    override fun cleanup() {
        if (messenger != VK_NULL_HANDLE) vkDestroyDebugUtilsMessengerEXT(vkInstance, messenger, null)
        callback?.free()
        vkDestroyInstance(vkInstance, null)
    }
}
