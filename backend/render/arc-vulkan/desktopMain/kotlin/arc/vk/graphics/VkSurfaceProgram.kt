package arc.vk.graphics

import arc.graphics.DrawerMode
import arc.graphics.SurfaceData
import arc.graphics.SurfaceProgram
import arc.graphics.SurfaceStages
import arc.graphics.TextureSampling
import arc.vk.device.VulkanBuffer
import arc.vk.graphics.vertex.VulkanVertexLayout
import arc.vk.texture.VkTexture
import arc.vk.util.VkUtils.asLimit
import arc.vk.util.VkUtils.vkCheck
import java.nio.ByteBuffer
import org.lwjgl.system.MemoryStack
import org.lwjgl.util.shaderc.Shaderc as Compiler
import org.lwjgl.vulkan.EXTMeshShader as Mesh
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkComputePipelineCreateInfo
import org.lwjgl.vulkan.VkDescriptorBufferInfo
import org.lwjgl.vulkan.VkDescriptorImageInfo
import org.lwjgl.vulkan.VkDescriptorPoolCreateInfo
import org.lwjgl.vulkan.VkDescriptorPoolSize
import org.lwjgl.vulkan.VkDescriptorSetAllocateInfo
import org.lwjgl.vulkan.VkDescriptorSetLayoutBinding
import org.lwjgl.vulkan.VkDescriptorSetLayoutCreateInfo
import org.lwjgl.vulkan.VkMemoryBarrier
import org.lwjgl.vulkan.VkPipelineLayoutCreateInfo
import org.lwjgl.vulkan.VkPushConstantRange
import org.lwjgl.vulkan.VkShaderModuleCreateInfo
import org.lwjgl.vulkan.VkWriteDescriptorSet

/** Dynamic outputs are private to each in-flight frame. Material resources are shared. */
@Suppress("MagicNumber")
internal class VkSurfaceProgram(stages: SurfaceStages, data: SurfaceData) : VkResource(), SurfaceProgram {

    private val images = mutableListOf<VkTexture>()
    private var sampler: VkTextureSampler? = null
    private val buffers = mutableListOf<VulkanBuffer>()
    private val outputs = mutableListOf<VulkanBuffer>()
    private val parameterWords = data.parameterWords
    private val sets = LongArray(if (parameterWords == 0) 1 else VkRenderContext.FRAMES_IN_FLIGHT)
    private val modules = mutableMapOf<Int, Long>()
    private val pipelines = mutableMapOf<VulkanPipelineKey, Long>()
    private val mesh = stages.mesh != null
    private val separate = data.separateQueue
    private val groups = data.groups
    private var lastKey: VulkanPipelineKey? = null
    private var lastPipeline = 0L
    private var descriptors = 0L
    private var pool = 0L
    private var updated = -1L
    private var layout = 0L
    private var kernel = 0L
    private var prepared = false

    override val allocatedBytes: Long
        get() = buffers.sumOf { it.allocatedBytes } + outputs.sumOf { it.allocatedBytes } + images.sumOf { it.allocatedBytes }

    init {
        val caps = context.capabilities
        stages.validate(caps.stages)
        require(parameterWords * 4 <= device.physical.limits.maxPushConstantsSize())
        require(!separate || caps.stages.computeQueue)
        require(data.table.size == 1 || caps.stages.storageTable)
        require(data.table.size < caps.maxStorageBuffers)
        require(data.textures.isEmpty() || caps.stages.textureTable)
        require(data.textures.size <= caps.maxTextureUnits)
        require(data.textures.size + data.table.size + 1L <= device.physical.limits.maxPerStageResources().asLimit())
        val limit = checkNotNull(caps.maxTextureDimension)
        require(data.textures.all { it.width <= limit && it.height <= limit })
        require(data.words * 4L <= caps.maxStorageBufferRange && data.table.all { it.size * 4L <= caps.maxStorageBufferRange })
        require(groups.toUInt() <= device.physical.limits.maxComputeWorkGroupCount(0).toUInt())
        try {
            repeat(sets.size) {
                outputs += VulkanBuffer(device, data.words * 4, VK.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT, deviceOnly = true)
            }
            for (values in data.table) {
                val buffer = VulkanBuffer(device, Math.multiplyExact(values.size, 4), VK.VK_BUFFER_USAGE_STORAGE_BUFFER_BIT)
                buffers += buffer
                buffer.mapped.asIntBuffer().put(values)
                buffer.flush(buffer.size)
            }
            if (data.textures.isNotEmpty()) {
                sampler = VkTextureSampler(TextureSampling.NEAREST)
                for (image in data.textures) images += VkTexture(image.width, image.height, ByteBuffer.wrap(image.pixels), false)
            }
            MemoryStack.stackPush().use { stack ->
                createLayout(stack)
                createBindings(stack)
                compile(stack, stages, data.kernel)
            }
            device.track(this)
        } catch (failure: Throwable) {
            destroy()
            throw failure
        }
    }

    private fun createLayout(stack: MemoryStack) {
        val bindings = VkDescriptorSetLayoutBinding.calloc(if (images.isEmpty()) 2 else 3, stack)
        bindings[0].binding(0).descriptorType(VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(1)
            .stageFlags(VK.VK_SHADER_STAGE_COMPUTE_BIT or VK.VK_SHADER_STAGE_FRAGMENT_BIT)
        bindings[1].binding(1).descriptorType(VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER).descriptorCount(buffers.size)
            .stageFlags(VK.VK_SHADER_STAGE_FRAGMENT_BIT)
        if (images.isNotEmpty()) {
            bindings[2].binding(2).descriptorType(VK.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER).descriptorCount(images.size)
                .stageFlags(VK.VK_SHADER_STAGE_FRAGMENT_BIT)
        }
        val info = VkDescriptorSetLayoutCreateInfo.calloc(stack).`sType$Default`().pBindings(bindings)
        val result = stack.mallocLong(1)
        vkCheck(VK.vkCreateDescriptorSetLayout(device.handle, info, null, result), "Create surface bindings")
        descriptors = result[0]
        val create = VkPipelineLayoutCreateInfo.calloc(stack).`sType$Default`().pSetLayouts(stack.longs(descriptors))
        if (parameterWords > 0) {
            val range = VkPushConstantRange.calloc(1, stack).stageFlags(VK.VK_SHADER_STAGE_COMPUTE_BIT).size(parameterWords * 4)
            create.pPushConstantRanges(range)
        }
        vkCheck(VK.vkCreatePipelineLayout(device.handle, create, null, result), "Create surface layout")
        layout = result[0]
    }

    private fun compile(stack: MemoryStack, stages: SurfaceStages, source: String) {
        val compiler = Compiler.shaderc_compiler_initialize()
        check(compiler != 0L)
        val options = Compiler.shaderc_compile_options_initialize()
        try {
            check(options != 0L)
            Compiler.shaderc_compile_options_set_target_env(options, Compiler.shaderc_target_env_vulkan, Compiler.shaderc_env_version_vulkan_1_2)
            Compiler.shaderc_compile_options_set_optimization_level(options, Compiler.shaderc_optimization_level_performance)
            fun module(text: String, kind: Int): Long {
                val result = Compiler.shaderc_compile_into_spv(compiler, text, kind, "surface", "main", options)
                check(result != 0L)
                try {
                    require(Compiler.shaderc_result_get_compilation_status(result) == Compiler.shaderc_compilation_status_success) {
                        Compiler.shaderc_result_get_error_message(result).orEmpty()
                    }
                    val info = VkShaderModuleCreateInfo.calloc(stack).`sType$Default`()
                        .pCode(checkNotNull(Compiler.shaderc_result_get_bytes(result)))
                    val output = stack.mallocLong(1)
                    vkCheck(VK.vkCreateShaderModule(device.handle, info, null, output), "Create surface module")
                    return output[0]
                } finally {
                    Compiler.shaderc_result_release(result)
                }
            }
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
                kernel = output[0]
            } finally {
                VK.vkDestroyShaderModule(device.handle, compute, null)
            }
        } finally {
            if (options != 0L) Compiler.shaderc_compile_options_release(options)
            Compiler.shaderc_compiler_release(compiler)
        }
    }

    // The table is immutable. A frame pool would rewrite every descriptor for every draw.
    private fun createBindings(stack: MemoryStack) {
        val sizes = VkDescriptorPoolSize.calloc(if (images.isEmpty()) 1 else 2, stack)
        sizes[0].set(VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER, (buffers.size + 1) * sets.size)
        if (images.isNotEmpty()) sizes[1].set(VK.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER, images.size * sets.size)
        val create = VkDescriptorPoolCreateInfo.calloc(stack).`sType$Default`().maxSets(sets.size).pPoolSizes(sizes)
        val result = stack.mallocLong(1)
        vkCheck(VK.vkCreateDescriptorPool(device.handle, create, null, result), "Create surface descriptor pool")
        pool = result[0]
        val allocate = VkDescriptorSetAllocateInfo.calloc(stack).`sType$Default`()
            .descriptorPool(pool)
            .pSetLayouts(stack.longs(descriptors))
        for (index in sets.indices) {
            vkCheck(VK.vkAllocateDescriptorSets(device.handle, allocate, result), "Allocate surface descriptors")
            sets[index] = result[0]
            writeBindings(stack, sets[index], outputs[index])
        }
    }

    private fun writeBindings(stack: MemoryStack, set: Long, output: VulkanBuffer) {
        VkDescriptorBufferInfo.calloc(buffers.size + 1).use { info ->
            info[0].buffer(output.handle).range(output.size.toLong())
            buffers.forEachIndexed { index, buffer ->
                info[index + 1].buffer(buffer.handle).range(buffer.size.toLong())
            }
            val writes = VkWriteDescriptorSet.calloc(2, stack)
            for (binding in 0..1) {
                val count = if (binding == 0) 1 else buffers.size
                writes[binding].`sType$Default`().dstSet(set).dstBinding(binding).descriptorCount(count)
                    .descriptorType(VK.VK_DESCRIPTOR_TYPE_STORAGE_BUFFER)
                    .pBufferInfo(info.slice(binding, count))
            }
            VK.vkUpdateDescriptorSets(device.handle, writes, null)
        }
    }

    private fun uploadImages(stack: MemoryStack, set: Long) {
        val filter = checkNotNull(sampler)
        VkDescriptorImageInfo.calloc(images.size).use { info ->
            images.forEachIndexed { index, image ->
                info[index].sampler(filter.handle).imageView(image.prepare().view)
                    .imageLayout(VK.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
            }
            val write = VkWriteDescriptorSet.calloc(1, stack).`sType$Default`().dstSet(set).dstBinding(2)
                .descriptorCount(images.size)
                .descriptorType(VK.VK_DESCRIPTOR_TYPE_COMBINED_IMAGE_SAMPLER)
                .pImageInfo(info)
            VK.vkUpdateDescriptorSets(device.handle, write, null)
        }
    }

    override fun update(parameters: IntArray) {
        checkOpen()
        require(parameterWords > 0 && parameters.size == parameterWords)
        check(updated != device.serial) { "Surface already updated for this frame" }
        MemoryStack.stackPush().use { stack ->
            prepare(stack, sets[context.frameIndex], parameters)
        }
        updated = device.serial
    }

    private fun prepare(stack: MemoryStack, set: Long, parameters: IntArray? = null) {
        val frame = context.transferFrame
        if (!prepared && images.isNotEmpty()) sets.forEach { uploadImages(stack, it) }
        fun dispatch(buffer: VkCommandBuffer) {
            val point = VK.VK_PIPELINE_BIND_POINT_COMPUTE
            VK.vkCmdBindPipeline(buffer, point, kernel)
            VK.vkCmdBindDescriptorSets(buffer, point, layout, 0, stack.longs(set), null)
            if (parameters != null) {
                val values = stack.mallocInt(parameterWords).put(parameters).flip()
                VK.vkCmdPushConstants(buffer, layout, VK.VK_SHADER_STAGE_COMPUTE_BIT, 0, values)
            }
            VK.vkCmdDispatch(buffer, groups, 1, 1)
        }
        if (separate) {
            frame.compute(stack, ::dispatch)
        } else {
            dispatch(frame.command)
            val barrier = VkMemoryBarrier.calloc(1, stack).`sType$Default`()
                .srcAccessMask(VK.VK_ACCESS_SHADER_WRITE_BIT)
                .dstAccessMask(VK.VK_ACCESS_SHADER_READ_BIT)
            VK.vkCmdPipelineBarrier(frame.command, VK.VK_PIPELINE_STAGE_COMPUTE_SHADER_BIT,
                VK.VK_PIPELINE_STAGE_FRAGMENT_SHADER_BIT, 0, barrier, null, null)
        }
        prepared = true
    }

    override fun draw(count: Int) {
        checkOpen()
        require(count in 0..if (mesh) context.capabilities.stages.maxTaskGroups else Int.MAX_VALUE / 3)
        if (count == 0) return
        check(parameterWords == 0 || updated == device.serial) { "Update the surface before drawing this frame" }
        val bindings = sets[if (parameterWords == 0) 0 else context.frameIndex]
        val state = context.state.pipelineState()
        val pass = context.attachments.pass
        val previous = lastKey
        if (previous == null || previous.pass !== pass || previous.state != state) {
            val key = VulkanPipelineKey(pass, VulkanVertexLayout.EMPTY, DrawerMode.TRIANGLES, state)
            lastPipeline = pipelines.getOrPut(key) { VulkanPipeline.create(device, key, layout, modules) }
            lastKey = key
        }
        MemoryStack.stackPush().use { stack ->
            if (!prepared) prepare(stack, bindings)
            context.encoder.procedural(stack, lastPipeline) {
                val command = context.frame.command
                VK.vkCmdBindDescriptorSets(command, VK.VK_PIPELINE_BIND_POINT_GRAPHICS, layout, 0, stack.longs(bindings), null)
                if (mesh) Mesh.vkCmdDrawMeshTasksEXT(command, count, 1, 1) else VK.vkCmdDraw(command, count * 3, 1, 0, 0)
                context.device.statistics.recordDraw(1)
            }
        }
    }

    override fun destroy() {
        pipelines.values.forEach { VK.vkDestroyPipeline(device.handle, it, null) }
        modules.values.forEach { VK.vkDestroyShaderModule(device.handle, it, null) }
        VK.vkDestroyPipeline(device.handle, kernel, null)
        VK.vkDestroyPipelineLayout(device.handle, layout, null)
        VK.vkDestroyDescriptorPool(device.handle, pool, null)
        VK.vkDestroyDescriptorSetLayout(device.handle, descriptors, null)
        outputs.forEach { it.cleanup() }
        buffers.forEach { it.cleanup() }
        images.forEach { it.cleanup() }
        sampler?.cleanup()
    }
}
