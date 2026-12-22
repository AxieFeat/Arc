package arc.vk.graphics

import arc.graphics.SurfaceStages
import arc.vk.device.VulkanDevice
import arc.vk.shader.VulkanShaderCompiler
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.util.shaderc.Shaderc as Compiler
import org.lwjgl.vulkan.EXTMeshShader as Mesh
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkComputePipelineCreateInfo

internal class VkSurfaceCompiler(private val device: VulkanDevice, private val stack: MemoryStack) {

    fun compile(stages: SurfaceStages, source: String, layout: Long, modules: MutableMap<Int, Long>): Long {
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
            vkCheck(VK.vkCreateComputePipelines(device.handle, 0, info, null, output), "Create surface kernel")
            return output[0]
        } finally {
            VK.vkDestroyShaderModule(device.handle, compute, null)
        }
    }

    private fun module(text: String, kind: Int): Long {
        return device.shaders.compile(text, kind, "surface", VulkanShaderCompiler.Profile.SURFACE) { bytes ->
            device.handle.createModule(stack, bytes)
        }
    }
}
