package arc.vk.graphics

import arc.graphics.SurfaceStages
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.util.shaderc.Shaderc as Compiler
import org.lwjgl.vulkan.EXTMeshShader as Mesh
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkDevice
import org.lwjgl.vulkan.VkComputePipelineCreateInfo
import org.lwjgl.vulkan.VkShaderModuleCreateInfo

internal class VkSurfaceCompiler(private val device: VkDevice, private val stack: MemoryStack) {

    private var compiler = 0L
    private var options = 0L

    fun compile(stages: SurfaceStages, source: String, layout: Long, modules: MutableMap<Int, Long>): Long {
        compiler = Compiler.shaderc_compiler_initialize()
        check(compiler != 0L)
        options = Compiler.shaderc_compile_options_initialize()
        try {
            check(options != 0L)
            Compiler.shaderc_compile_options_set_target_env(options, Compiler.shaderc_target_env_vulkan, Compiler.shaderc_env_version_vulkan_1_2)
            Compiler.shaderc_compile_options_set_optimization_level(options, Compiler.shaderc_optimization_level_performance)

            stages.vertex?.let { modules[VK.VK_SHADER_STAGE_VERTEX_BIT] = module(it, Compiler.shaderc_vertex_shader) }
            stages.control?.let { modules[VK.VK_SHADER_STAGE_TESSELLATION_CONTROL_BIT] = module(it, Compiler.shaderc_tess_control_shader) }
            stages.evaluation?.let {
                modules[VK.VK_SHADER_STAGE_TESSELLATION_EVALUATION_BIT] = module(it, Compiler.shaderc_tess_evaluation_shader)
            }
            stages.geometry?.let { modules[VK.VK_SHADER_STAGE_GEOMETRY_BIT] = module(it, Compiler.shaderc_geometry_shader) }
            stages.task?.let { modules[Mesh.VK_SHADER_STAGE_TASK_BIT_EXT] = module(it, Compiler.shaderc_task_shader) }
            stages.mesh?.let { modules[Mesh.VK_SHADER_STAGE_MESH_BIT_EXT] = module(it, Compiler.shaderc_mesh_shader) }
            modules[VK.VK_SHADER_STAGE_FRAGMENT_BIT] = module(stages.fragment, Compiler.shaderc_fragment_shader)
            val compute = module(source, Compiler.shaderc_compute_shader)
            try {
                val info = VkComputePipelineCreateInfo.calloc(1, stack).`sType$Default`().layout(layout)
                info.stage().`sType$Default`().module(compute).stage(VK.VK_SHADER_STAGE_COMPUTE_BIT).pName(stack.UTF8("main"))
                val output = stack.mallocLong(1)
                vkCheck(VK.vkCreateComputePipelines(device, 0, info, null, output), "Create surface kernel")
                return output[0]
            } finally {
                VK.vkDestroyShaderModule(device, compute, null)
            }
        } finally {
            if (options != 0L) Compiler.shaderc_compile_options_release(options)
            Compiler.shaderc_compiler_release(compiler)
        }
    }

    private fun module(text: String, kind: Int): Long {
        val result = Compiler.shaderc_compile_into_spv(compiler, text, kind, "surface", "main", options)
        check(result != 0L)
        try {
            require(Compiler.shaderc_result_get_compilation_status(result) == Compiler.shaderc_compilation_status_success) {
                Compiler.shaderc_result_get_error_message(result).orEmpty()
            }
            val info = VkShaderModuleCreateInfo.calloc(stack).`sType$Default`()
                .pCode(checkNotNull(Compiler.shaderc_result_get_bytes(result)))
            val output = stack.mallocLong(1)
            vkCheck(VK.vkCreateShaderModule(device, info, null, output), "Create surface module")
            return output[0]
        } finally {
            Compiler.shaderc_result_release(result)
        }
    }
}
