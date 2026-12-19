package arc.vk.shader

import arc.graphics.DrawerMode
import arc.graphics.GraphicsStatistics
import arc.shader.spirvVertexLocations
import arc.util.pattern.Cleanable
import arc.vk.device.VulkanDevice
import arc.vk.graphics.VkGraphicsBuffer
import arc.vk.graphics.VulkanPass
import arc.vk.graphics.VulkanPipeline
import arc.vk.graphics.VulkanPipelineKey
import arc.vk.graphics.VulkanState
import arc.vk.graphics.vertex.VulkanVertexLayout
import arc.vk.util.VkUtils.asLimit
import arc.vk.util.VkUtils.vkCheck
import java.nio.ByteBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil
import org.lwjgl.util.shaderc.Shaderc.shaderc_compilation_status_success
import org.lwjgl.util.shaderc.Shaderc.shaderc_compile_into_spv
import org.lwjgl.util.shaderc.Shaderc.shaderc_compile_options_initialize
import org.lwjgl.util.shaderc.Shaderc.shaderc_compile_options_release
import org.lwjgl.util.shaderc.Shaderc.shaderc_compile_options_set_auto_map_locations
import org.lwjgl.util.shaderc.Shaderc.shaderc_compile_options_set_optimization_level
import org.lwjgl.util.shaderc.Shaderc.shaderc_compile_options_set_target_env
import org.lwjgl.util.shaderc.Shaderc.shaderc_compiler_initialize
import org.lwjgl.util.shaderc.Shaderc.shaderc_compiler_release
import org.lwjgl.util.shaderc.Shaderc.shaderc_env_version_vulkan_1_1
import org.lwjgl.util.shaderc.Shaderc.shaderc_glsl_fragment_shader
import org.lwjgl.util.shaderc.Shaderc.shaderc_glsl_vertex_shader
import org.lwjgl.util.shaderc.Shaderc.shaderc_optimization_level_performance
import org.lwjgl.util.shaderc.Shaderc.shaderc_result_get_bytes
import org.lwjgl.util.shaderc.Shaderc.shaderc_result_get_compilation_status
import org.lwjgl.util.shaderc.Shaderc.shaderc_result_get_error_message
import org.lwjgl.util.shaderc.Shaderc.shaderc_result_release
import org.lwjgl.util.shaderc.Shaderc.shaderc_target_env_vulkan
import org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER
import org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER
import org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE
import org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_FRAGMENT_BIT
import org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_VERTEX_BIT
import org.lwjgl.vulkan.VK10.vkCreateDescriptorSetLayout
import org.lwjgl.vulkan.VK10.vkCreatePipelineLayout
import org.lwjgl.vulkan.VK10.vkCreateShaderModule
import org.lwjgl.vulkan.VK10.vkDestroyDescriptorSetLayout
import org.lwjgl.vulkan.VK10.vkDestroyPipeline
import org.lwjgl.vulkan.VK10.vkDestroyPipelineLayout
import org.lwjgl.vulkan.VK10.vkDestroyShaderModule
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo
import org.lwjgl.vulkan.VkPushConstantRange
import org.lwjgl.vulkan.VkShaderModuleCreateInfo

internal class VulkanProgram(
    val device: VulkanDevice,
    val source: VulkanShaderSource,
    binary: Pair<ByteArray, ByteArray>? = null
) : Cleanable {

    private var inputs: Set<Int>? = null
    private var vertex = VK_NULL_HANDLE
    private var fragment = VK_NULL_HANDLE
    var descriptors = VK_NULL_HANDLE
        private set
    var layout = VK_NULL_HANDLE
        private set

    val stages = VK_SHADER_STAGE_VERTEX_BIT or VK_SHADER_STAGE_FRAGMENT_BIT
    val values: ByteBuffer? = if (source.size == 0) null else MemoryUtil.memCalloc(source.size)
    val blocks = arrayOfNulls<VkUniformBuffer>(source.blocks.size)
    val units = IntArray(source.samplers.size)
    val storage = arrayOfNulls<VkGraphicsBuffer>(source.buffers.size)
    private val pipelines = mutableMapOf<VulkanPipelineKey, Long>()
    private var lastKey: VulkanPipelineKey? = null
    private var lastPipeline = VK_NULL_HANDLE

    init {
        try {
            checkLimits()
            if (binary != null) {
                inputs = spirvVertexLocations(ByteBuffer.wrap(binary.first))
                vertex = module(binary.first)
                fragment = module(binary.second)
            } else {
                val compiler = shaderc_compiler_initialize()
                check(compiler != 0L) { "Could not initialize shaderc" }
                try {
                    val options = shaderc_compile_options_initialize()
                    check(options != 0L) { "Could not initialize shaderc options" }
                    try {
                        shaderc_compile_options_set_auto_map_locations(options, true)
                        shaderc_compile_options_set_optimization_level(options, shaderc_optimization_level_performance)
                        shaderc_compile_options_set_target_env(options, shaderc_target_env_vulkan, shaderc_env_version_vulkan_1_1)

                        vertex = compile(compiler, options, source.vertexCode, shaderc_glsl_vertex_shader, "vertex")
                        fragment = compile(compiler, options, source.fragmentCode, shaderc_glsl_fragment_shader, "fragment")
                    } finally {
                        shaderc_compile_options_release(options)
                    }
                } finally {
                    shaderc_compiler_release(compiler)
                }
            }
            createLayout()
        } catch (failure: Throwable) {
            cleanup()
            throw failure
        }
    }

    private fun module(bytes: ByteArray): Long {
        val code = MemoryUtil.memAlloc(bytes.size)
        try {
            code.put(bytes).flip()
            MemoryStack.stackPush().use { stack ->
                val info = VkShaderModuleCreateInfo.calloc(stack).`sType$Default`().pCode(code)
                val result = stack.mallocLong(1)
                vkCheck(vkCreateShaderModule(device.handle, info, null, result), "Create packaged shader module")
                return result[0]
            }
        } finally {
            MemoryUtil.memFree(code)
        }
    }

    private fun checkLimits() {
        val limits = device.physical.limits
        val buffers = blocks.size + if (source.dynamic) 1 else 0
        require(source.size <= limits.maxUniformBufferRange().asLimit()) { "Shader uniforms exceed the device limit" }
        require(units.size <= device.physical.maxTextureUnits) { "Too many texture samplers" }
        val available = limits.maxPerStageDescriptorUniformBuffers().asLimit()
        require(blocks.size <= limits.maxDescriptorSetUniformBuffers().asLimit() && buffers <= available) {
            "Too many uniform buffers"
        }
        // The fragment stage also writes one color attachment.
        require(storage.size <= limits.maxPerStageDescriptorStorageBuffers().asLimit() &&
                storage.size <= limits.maxDescriptorSetStorageBuffers().asLimit()) { "Too many storage buffers" }
        require(units.size + buffers + storage.size < limits.maxPerStageResources().asLimit()) { "Too many shader resources" }
    }

    private fun compile(compiler: Long, options: Long, code: String, kind: Int, stage: String): Long {
        val compiled = shaderc_compile_into_spv(compiler, code, kind, stage, "main", options)
        check(compiled != 0L) { "Failed to compile $stage shader" }
        try {
            check(shaderc_result_get_compilation_status(compiled) == shaderc_compilation_status_success) {
                "Failed to compile $stage shader: ${shaderc_result_get_error_message(compiled)}"
            }

            MemoryStack.stackPush().use { stack ->
                val bytes = checkNotNull(shaderc_result_get_bytes(compiled))
                if (kind == shaderc_glsl_vertex_shader) inputs = spirvVertexLocations(bytes)
                val info = VkShaderModuleCreateInfo.calloc(stack).`sType$Default`().pCode(bytes)
                val result = stack.mallocLong(1)
                vkCheck(vkCreateShaderModule(device.handle, info, null, result), "Create $stage shader module")
                return result[0]
            }
        } finally {
            shaderc_result_release(compiled)
        }
    }

    private fun createLayout() {
        MemoryStack.stackPush().use { stack ->
            val count = units.size + blocks.size + storage.size + if (source.dynamic) 1 else 0
            val result = stack.mallocLong(1)
            val info = VkPipelineLayoutCreateInfo.calloc(stack).`sType$Default`()

            if (count > 0) {
                val bindings = VkDescriptorSetLayoutBinding.calloc(count, stack)
                for (i in 0 until count) {
                    val type = when {
                        i < units.size -> VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER
                        i < units.size + blocks.size -> VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER
                        i < units.size + blocks.size + storage.size -> org.lwjgl.vulkan.VK10.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER
                        else -> VK_DESCRIPTOR_TYPE_UNIFORM_BUFFER_DYNAMIC
                    }
                    bindings[i].binding(i).descriptorCount(1).descriptorType(type).stageFlags(stages)
                }
                val create = VkDescriptorSetLayoutCreateInfo.calloc(stack).`sType$Default`().pBindings(bindings)
                vkCheck(vkCreateDescriptorSetLayout(device.handle, create, null, result), "Create descriptor layout")
                descriptors = result[0]
                info.pSetLayouts(stack.longs(descriptors))
            }

            if (source.push) {
                val range = VkPushConstantRange.calloc(1, stack).stageFlags(stages).size(source.size)
                info.pPushConstantRanges(range)
            }
            vkCheck(vkCreatePipelineLayout(device.handle, info, null, result), "Create pipeline layout")
            layout = result[0]
        }
    }

    fun pipeline(
        pass: VulkanPass,
        vertices: VulkanVertexLayout,
        mode: DrawerMode,
        state: VulkanState,
        statistics: GraphicsStatistics? = null
    ): Long {
        // Consecutive draws usually differ only in their buffers, textures and uniforms.
        lastKey?.let {
            val sameInput = it.mode == mode && it.vertices == vertices
            if (sameInput && it.pass === pass && it.state == state) return lastPipeline
        }

        val key = VulkanPipelineKey(pass, vertices, mode, state.pipelineState())
        lastPipeline = pipelines.getOrPut(key) {
            val active = inputs?.let { locations ->
                val attributes = vertices.attributes.filter { it.location in locations }
                key.copy(vertices = vertices.copy(attributes = attributes))
            } ?: key

            VulkanPipeline.create(device, active, vertex, fragment, layout).also { statistics?.recordGeometryCacheMiss() }
        }
        lastKey = key
        return lastPipeline
    }

    override fun cleanup() {
        pipelines.values.forEach { vkDestroyPipeline(device.handle, it, null) }
        vkDestroyPipelineLayout(device.handle, layout, null)
        vkDestroyDescriptorSetLayout(device.handle, descriptors, null)
        vkDestroyShaderModule(device.handle, vertex, null)
        vkDestroyShaderModule(device.handle, fragment, null)
        MemoryUtil.memFree(values)
    }
}
