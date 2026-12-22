package arc.raytracing.vk

import arc.raytracing.RayTracingShaderTable
import arc.vk.VulkanAccess
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.KHRRayTracingPipeline as RT
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkStridedDeviceAddressRegionKHR

@Suppress("MagicNumber") // Record indices match the shader groups passed to the pipeline.
internal class RayTable(owner: VkRays, pipeline: Long) : RayTracingShaderTable, AutoCloseable {

    private val properties = owner.limits.stages
    private val bytes = properties.shaderGroupHandleSize()
    override val alignment = properties.shaderGroupBaseAlignment()
    override val stride = bytes.toLong().align(maxOf(properties.shaderGroupHandleAlignment(), alignment)).toInt()
    private val buffer: VulkanAccess.Allocation
    private val base: Long

    init {
        require(stride <= properties.maxShaderGroupStride())
        MemoryStack.stackPush().use { stack ->
            val handles = stack.malloc(bytes * 3)
            checkStatus(RT.vkGetRayTracingShaderGroupHandlesKHR(owner.driver.handle, pipeline, 0, 3, handles), "Read ray groups")
            buffer = owner.driver.allocate((3L * stride + alignment), RT.VK_BUFFER_USAGE_SHADER_BINDING_TABLE_BIT_KHR, mapped = true)
            try {
                base = buffer.address.align(alignment)
                val offset = (base - buffer.address).toInt()
                val packed = stack.calloc(offset + stride * 3)
                repeat(3) { packed.put(offset + stride * it, handles, bytes * it, bytes) }
                buffer.write(packed)
            } catch (failure: Throwable) {
                buffer.close()
                throw failure
            }
        }
    }

    fun trace(stack: MemoryStack, command: VkCommandBuffer, width: Int, height: Int) {
        require(width.toLong() * height <= properties.maxRayDispatchInvocationCount().toUInt().toLong())

        val callable = VkStridedDeviceAddressRegionKHR.calloc(stack)
        RT.vkCmdTraceRaysKHR(command, record(stack, 0), record(stack, 1), record(stack, 2), callable, width, height, 1)
    }

    private fun record(stack: MemoryStack, index: Int) = VkStridedDeviceAddressRegionKHR.calloc(stack)
        .deviceAddress(base + stride * index)
        .stride(stride.toLong())
        .size(stride.toLong())

    override fun close() {
        buffer.close()
    }
}
