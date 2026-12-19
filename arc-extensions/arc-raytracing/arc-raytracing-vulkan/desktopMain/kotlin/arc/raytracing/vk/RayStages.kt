package arc.raytracing.vk

import arc.raytracing.RayTracingPipelineDescription
import arc.raytracing.RayTracingShaderTable
import arc.vk.VulkanAccess
import org.lwjgl.system.MemoryStack
import org.lwjgl.util.shaderc.Shaderc as Compiler
import org.lwjgl.vulkan.KHRRayTracingPipeline as RT
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkComputePipelineCreateInfo
import org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo
import org.lwjgl.vulkan.VkRayTracingPipelineCreateInfoKHR
import org.lwjgl.vulkan.VkRayTracingShaderGroupCreateInfoKHR
import org.lwjgl.vulkan.VkShaderModuleCreateInfo
import org.lwjgl.vulkan.VkStridedDeviceAddressRegionKHR

internal class RayStages(private val driver: VulkanAccess, private val layout: Long) {

    private val device = driver.handle
    private val modules = mutableListOf<Long>()

    fun create(stack: MemoryStack, query: String?, pipeline: RayTracingPipelineDescription?): Long {
        val compiler = Compiler.shaderc_compiler_initialize()
        check(compiler != 0L)
        val options = Compiler.shaderc_compile_options_initialize()
        try {
            check(options != 0L)
            Compiler.shaderc_compile_options_set_target_env(options, Compiler.shaderc_target_env_vulkan, Compiler.shaderc_env_version_vulkan_1_2)
            Compiler.shaderc_compile_options_set_target_spirv(options, Compiler.shaderc_spirv_version_1_4)
            fun module(source: String, kind: Int) = compile(stack, compiler, options, source, kind)
            if (query != null) {
                val info = VkComputePipelineCreateInfo.calloc(1, stack).`sType$Default`().layout(layout)
                info.stage().`sType$Default`().stage(VK.VK_SHADER_STAGE_COMPUTE_BIT)
                    .module(module(query, Compiler.shaderc_glsl_compute_shader))
                    .pName(stack.UTF8("main"))
                val result = stack.mallocLong(1)
                checkStatus(VK.vkCreateComputePipelines(device, 0, info, null, result), "Create query pipeline")
                return result[0]
            }

            val stages = checkNotNull(pipeline)
            module(stages.generation, Compiler.shaderc_glsl_raygen_shader)
            module(stages.miss, Compiler.shaderc_glsl_miss_shader)
            module(stages.closestHit, Compiler.shaderc_glsl_closesthit_shader)
            stages.anyHit?.let { module(it, Compiler.shaderc_glsl_anyhit_shader) }
            return link(stack, stages.recursion)
        } finally {
            modules.forEach { VK.vkDestroyShaderModule(device, it, null) }
            if (options != 0L) Compiler.shaderc_compile_options_release(options)
            Compiler.shaderc_compiler_release(compiler)
        }
    }

    private fun compile(stack: MemoryStack, compiler: Long, options: Long, source: String, kind: Int): Long {
        val result = Compiler.shaderc_compile_into_spv(compiler, source, kind, "stage-$kind", "main", options)
        check(result != 0L)
        try {
            require(Compiler.shaderc_result_get_compilation_status(result) == Compiler.shaderc_compilation_status_success) {
                Compiler.shaderc_result_get_error_message(result).orEmpty()
            }
            val code = checkNotNull(Compiler.shaderc_result_get_bytes(result))
            val info = VkShaderModuleCreateInfo.calloc(stack).`sType$Default`().pCode(code)
            val handle = stack.mallocLong(1)
            checkStatus(VK.vkCreateShaderModule(device, info, null, handle), "Create ray module")
            return handle[0].also { modules.add(it) }
        } finally {
            Compiler.shaderc_result_release(result)
        }
    }

    @Suppress("MagicNumber")
    private fun link(stack: MemoryStack, recursion: Int): Long {
        val flags = intArrayOf(
            RT.VK_SHADER_STAGE_RAYGEN_BIT_KHR, RT.VK_SHADER_STAGE_MISS_BIT_KHR,
            RT.VK_SHADER_STAGE_CLOSEST_HIT_BIT_KHR, RT.VK_SHADER_STAGE_ANY_HIT_BIT_KHR
        )
        val stages = VkPipelineShaderStageCreateInfo.calloc(modules.size, stack)
        val main = stack.UTF8("main")
        modules.forEachIndexed { index, module ->
            stages[index].`sType$Default`().module(module).pName(main).stage(flags[index])
        }
        val unused = RT.VK_SHADER_UNUSED_KHR
        val groups = VkRayTracingShaderGroupCreateInfoKHR.calloc(3, stack)
        for (i in 0..2) {
            groups[i].`sType$Default`().generalShader(unused).closestHitShader(unused).anyHitShader(unused).intersectionShader(unused)
        }
        groups[0].type(RT.VK_RAY_TRACING_SHADER_GROUP_TYPE_GENERAL_KHR).generalShader(0)
        groups[1].type(RT.VK_RAY_TRACING_SHADER_GROUP_TYPE_GENERAL_KHR).generalShader(1)
        groups[2].type(RT.VK_RAY_TRACING_SHADER_GROUP_TYPE_TRIANGLES_HIT_GROUP_KHR).closestHitShader(2)
        if (modules.size == 4) groups[2].anyHitShader(3)
        val info = VkRayTracingPipelineCreateInfoKHR.calloc(1, stack).`sType$Default`()
            .pStages(stages)
            .pGroups(groups)
            .maxPipelineRayRecursionDepth(recursion)
            .layout(layout)
        val result = stack.mallocLong(1)
        checkStatus(RT.vkCreateRayTracingPipelinesKHR(device, 0, 0, info, null, result), "Link ray stages")
        return result[0]
    }
}

@Suppress("MagicNumber")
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
            base = buffer.address.align(alignment)
            val offset = (base - buffer.address).toInt()
            val packed = stack.calloc(offset + stride * 3)
            repeat(3) { packed.put(offset + stride * it, handles, bytes * it, bytes) }
            buffer.write(packed)
        }
    }

    fun trace(stack: MemoryStack, command: VkCommandBuffer, width: Int, height: Int) {
        require(width.toLong() * height <= properties.maxRayDispatchInvocationCount().toUInt().toLong())
        fun record(index: Int) = VkStridedDeviceAddressRegionKHR.calloc(stack)
            .deviceAddress(base + stride * index)
            .stride(stride.toLong())
            .size(stride.toLong())

        RT.vkCmdTraceRaysKHR(command, record(0), record(1), record(2), VkStridedDeviceAddressRegionKHR.calloc(stack), width, height, 1)
    }

    override fun close() = buffer.close()
}
