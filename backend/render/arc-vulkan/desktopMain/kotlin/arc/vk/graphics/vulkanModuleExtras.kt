package arc.vk.graphics

import arc.vk.util.VkUtils.vkCheck
import java.nio.ByteBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VK10
import org.lwjgl.util.shaderc.Shaderc
import org.lwjgl.vulkan.VkShaderModuleCreateInfo

internal fun VkDevice.createModule(stack: MemoryStack, bytes: ByteBuffer): Long {
    val info = VkShaderModuleCreateInfo.calloc(stack).`sType$Default`().pCode(bytes)
    val result = stack.mallocLong(1)
    vkCheck(VK10.vkCreateShaderModule(this, info, null, result), "Create shader module")

    return result[0]
}

internal fun VkDevice.computeModule(stack: MemoryStack, source: String): Long {
    val compiler = Shaderc.shaderc_compiler_initialize()
    check(compiler != 0L)
    try {
        val result = Shaderc.shaderc_compile_into_spv(compiler, source, Shaderc.shaderc_glsl_compute_shader, "compute", "main", 0)
        check(result != 0L)
        try {
            require(Shaderc.shaderc_result_get_compilation_status(result) == Shaderc.shaderc_compilation_status_success) {
                Shaderc.shaderc_result_get_error_message(result).orEmpty()
            }
            return createModule(stack, checkNotNull(Shaderc.shaderc_result_get_bytes(result)))
        } finally {
            Shaderc.shaderc_result_release(result)
        }
    } finally {
        Shaderc.shaderc_compiler_release(compiler)
    }
}
