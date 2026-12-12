package arc.vk.device

import arc.util.pattern.Cleanable
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.util.vma.Vma.vmaCreateAllocator
import org.lwjgl.util.vma.Vma.vmaDestroyAllocator
import org.lwjgl.util.vma.VmaAllocatorCreateInfo
import org.lwjgl.util.vma.VmaVulkanFunctions
import org.lwjgl.vulkan.KHRPortabilitySubset.VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME
import org.lwjgl.vulkan.KHRSwapchain.VK_KHR_SWAPCHAIN_EXTENSION_NAME
import org.lwjgl.vulkan.VK10.vkCreateDevice
import org.lwjgl.vulkan.VK10.vkCreateSemaphore
import org.lwjgl.vulkan.VK10.vkDestroyDevice
import org.lwjgl.vulkan.VK10.vkDeviceWaitIdle
import org.lwjgl.vulkan.VK10.vkGetDeviceQueue
import org.lwjgl.vulkan.VK11.VK_API_VERSION_1_1
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkDeviceCreateInfo
import org.lwjgl.vulkan.VkDeviceQueueCreateInfo
import org.lwjgl.vulkan.VkPhysicalDeviceFeatures
import org.lwjgl.vulkan.VkQueue
import org.lwjgl.vulkan.VkSemaphoreCreateInfo

internal class VulkanDevice(val physical: VulkanPhysicalDevice) : Cleanable {

    val handle: VkDevice
    val graphics: VkQueue
    val present: VkQueue
    val allocator: Long

    private val owner = Thread.currentThread()
    private val resources = linkedSetOf<Cleanable>()
    private var closed = false

    // A single graphics queue retires submissions in order.
    var serial = 0L
    var completed = 0L
    var retirement: MutableList<() -> Unit>? = null

    init {
        MemoryStack.stackPush().use { stack ->
            val families = setOf(physical.graphics, physical.present)
            val queues = VkDeviceQueueCreateInfo.calloc(families.size, stack)
            families.forEachIndexed { index, family ->
                queues[index].`sType$Default`().queueFamilyIndex(family).pQueuePriorities(stack.floats(1f))
            }

            val extensions = stack.mallocPointer(2).put(stack.UTF8(VK_KHR_SWAPCHAIN_EXTENSION_NAME))
            if (physical.portability) extensions.put(stack.UTF8(VK_KHR_PORTABILITY_SUBSET_EXTENSION_NAME))

            val features = VkPhysicalDeviceFeatures.calloc(stack)
                .fillModeNonSolid(physical.features.fillModeNonSolid())
                .logicOp(physical.features.logicOp())

            val info = VkDeviceCreateInfo.calloc(stack).`sType$Default`()
                .pQueueCreateInfos(queues)
                .pEnabledFeatures(features)
                .ppEnabledExtensionNames(extensions.flip())

            val result = stack.mallocPointer(1)
            vkCheck(vkCreateDevice(physical.handle, info, null, result), "Create logical device")
            handle = VkDevice(result[0], physical.handle, info)

            try {
                vkGetDeviceQueue(handle, physical.graphics, 0, result)
                graphics = VkQueue(result[0], handle)
                vkGetDeviceQueue(handle, physical.present, 0, result)
                present = VkQueue(result[0], handle)

                val instance = physical.handle.instance
                val functions = VmaVulkanFunctions.calloc(stack).set(instance, handle)
                val create = VmaAllocatorCreateInfo.calloc(stack)
                    .instance(instance)
                    .physicalDevice(physical.handle)
                    .device(handle)
                    .vulkanApiVersion(VK_API_VERSION_1_1)
                    .pVulkanFunctions(functions)

                vkCheck(vmaCreateAllocator(create, result), "Create Vulkan memory allocator")
                allocator = result[0]
            } catch (failure: Throwable) {
                vkDestroyDevice(handle, null)
                throw failure
            }
        }
    }

    fun checkThread() {
        check(!closed && owner === Thread.currentThread()) { "Vulkan requires the active render thread" }
    }

    fun track(resource: Cleanable) {
        checkThread()
        resources.add(resource)
    }

    fun release(resource: Cleanable, destroy: () -> Unit) {
        checkThread()
        resources.remove(resource)
        defer(destroy)
    }

    fun defer(destroy: () -> Unit) {
        val pending = retirement
        if (pending == null) destroy() else pending.add(destroy)
    }

    fun createSemaphore(): Long {
        MemoryStack.stackPush().use { stack ->
            val result = stack.mallocLong(1)
            val info = VkSemaphoreCreateInfo.calloc(stack).`sType$Default`()
            vkCheck(vkCreateSemaphore(handle, info, null, result), "Create semaphore")
            return result[0]
        }
    }

    fun releaseResources() {
        resources.toList().asReversed().forEach { it.cleanup() }
    }

    override fun cleanup() {
        if (closed) return

        checkThread()
        vkDeviceWaitIdle(handle)
        retirement = null
        releaseResources()
        vmaDestroyAllocator(allocator)
        vkDestroyDevice(handle, null)
        closed = true
    }
}
