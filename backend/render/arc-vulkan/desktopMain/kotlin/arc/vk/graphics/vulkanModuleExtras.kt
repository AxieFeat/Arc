package arc.vk.graphics

import arc.vk.device.VulkanDevice
import arc.vk.shader.VulkanShaderCompiler
import arc.vk.util.VkUtils.vkCheck
import java.nio.ByteBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.util.shaderc.Shaderc
import org.lwjgl.vulkan.VK10
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkShaderModuleCreateInfo

internal fun VkDevice.createModule(stack: MemoryStack, bytes: ByteBuffer): Long {
    val info = VkShaderModuleCreateInfo.calloc(stack).`sType$Default`().pCode(bytes)
    val result = stack.mallocLong(1)
    vkCheck(VK10.vkCreateShaderModule(this, info, null, result), "Create shader module")

    return result[0]
}

internal fun VulkanDevice.computeModule(stack: MemoryStack, source: String): Long {
    return shaders.compile(source, Shaderc.shaderc_glsl_compute_shader, "compute", VulkanShaderCompiler.Profile.COMPUTE) { bytes ->
        handle.createModule(stack, bytes)
    }
}
