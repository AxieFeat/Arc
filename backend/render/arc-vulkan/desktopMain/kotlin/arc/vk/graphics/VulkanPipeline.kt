package arc.vk.graphics

import arc.graphics.BlendEquation
import arc.graphics.BlendFactor
import arc.graphics.BlendState
import arc.graphics.ColorWriteMask
import arc.graphics.CompareFunction
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.DrawerMode
import arc.graphics.PolygonMode
import arc.graphics.RasterState
import arc.graphics.StencilOperation
import arc.graphics.StencilState
import arc.vk.device.VulkanDevice
import arc.vk.graphics.vertex.VulkanVertexLayout
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_DST_ALPHA
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_DST_COLOR
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE_MINUS_DST_ALPHA
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE_MINUS_DST_COLOR
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ONE_MINUS_SRC_COLOR
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_SRC_ALPHA
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_SRC_COLOR
import org.lwjgl.vulkan.VK10.VK_BLEND_FACTOR_ZERO
import org.lwjgl.vulkan.VK10.VK_BLEND_OP_ADD
import org.lwjgl.vulkan.VK10.VK_BLEND_OP_MAX
import org.lwjgl.vulkan.VK10.VK_BLEND_OP_MIN
import org.lwjgl.vulkan.VK10.VK_BLEND_OP_REVERSE_SUBTRACT
import org.lwjgl.vulkan.VK10.VK_BLEND_OP_SUBTRACT
import org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_A_BIT
import org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_B_BIT
import org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_G_BIT
import org.lwjgl.vulkan.VK10.VK_COLOR_COMPONENT_R_BIT
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_ALWAYS
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_EQUAL
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_GREATER
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_GREATER_OR_EQUAL
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_LESS
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_LESS_OR_EQUAL
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_NEVER
import org.lwjgl.vulkan.VK10.VK_COMPARE_OP_NOT_EQUAL
import org.lwjgl.vulkan.VK10.VK_CULL_MODE_BACK_BIT
import org.lwjgl.vulkan.VK10.VK_CULL_MODE_FRONT_AND_BACK
import org.lwjgl.vulkan.VK10.VK_CULL_MODE_FRONT_BIT
import org.lwjgl.vulkan.VK10.VK_CULL_MODE_NONE
import org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_SCISSOR
import org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_STENCIL_COMPARE_MASK
import org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_STENCIL_REFERENCE
import org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_STENCIL_WRITE_MASK
import org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_VIEWPORT
import org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_VERTEX_BUFFER_BIT
import org.lwjgl.vulkan.VK10.VK_FRONT_FACE_CLOCKWISE
import org.lwjgl.vulkan.VK10.VK_LOGIC_OP_COPY
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE
import org.lwjgl.vulkan.VK10.VK_POLYGON_MODE_FILL
import org.lwjgl.vulkan.VK10.VK_POLYGON_MODE_LINE
import org.lwjgl.vulkan.VK10.VK_POLYGON_MODE_POINT
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_LINE_LIST
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_LINE_STRIP
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_FAN
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST
import org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP
import org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_FRAGMENT_BIT
import org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_VERTEX_BIT
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_DECREMENT_AND_CLAMP
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_DECREMENT_AND_WRAP
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_INCREMENT_AND_CLAMP
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_INCREMENT_AND_WRAP
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_INVERT
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_KEEP
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_REPLACE
import org.lwjgl.vulkan.VK10.VK_STENCIL_OP_ZERO
import org.lwjgl.vulkan.VK10.VK_VERTEX_INPUT_RATE_INSTANCE
import org.lwjgl.vulkan.VK10.VK_VERTEX_INPUT_RATE_VERTEX
import org.lwjgl.vulkan.VK10.vkCreateGraphicsPipelines
import org.lwjgl.vulkan.VK10.vkGetPhysicalDeviceFormatProperties
import org.lwjgl.vulkan.VkFormatProperties
import org.lwjgl.vulkan.VkGraphicsPipelineCreateInfo
import org.lwjgl.vulkan.VkPipelineColorBlendAttachmentState
import org.lwjgl.vulkan.VkPipelineColorBlendStateCreateInfo
import org.lwjgl.vulkan.VkPipelineDepthStencilStateCreateInfo
import org.lwjgl.vulkan.VkPipelineDynamicStateCreateInfo
import org.lwjgl.vulkan.VkPipelineInputAssemblyStateCreateInfo
import org.lwjgl.vulkan.VkPipelineMultisampleStateCreateInfo
import org.lwjgl.vulkan.VkPipelineRasterizationStateCreateInfo
import org.lwjgl.vulkan.VkPipelineShaderStageCreateInfo
import org.lwjgl.vulkan.VkPipelineTessellationStateCreateInfo
import org.lwjgl.vulkan.VkPipelineVertexInputStateCreateInfo
import org.lwjgl.vulkan.VkPipelineViewportStateCreateInfo
import org.lwjgl.vulkan.VkVertexInputAttributeDescription
import org.lwjgl.vulkan.VkVertexInputBindingDescription

internal data class VulkanState(
    val blend: BlendState = BlendState.DISABLED,
    val depth: DepthState = DepthState(writeEnabled = true),
    val cull: CullMode = CullMode.NONE,
    val raster: RasterState = RasterState(),
    val mask: ColorWriteMask = ColorWriteMask.ALL,
    val stencil: StencilState = StencilState()
) {

    // Dynamic stencil values must not produce new pipelines for every clipping reference.
    fun pipelineState(): VulkanState {
        if (stencil.reference == 0 && stencil.compareMask == -1 && stencil.writeMask == -1) return this
        return copy(stencil = stencil.copy(reference = 0, compareMask = -1, writeMask = -1))
    }
}

internal data class VulkanPipelineKey(
    val pass: VulkanPass,
    val vertices: VulkanVertexLayout,
    val mode: DrawerMode,
    val state: VulkanState
)

internal object VulkanPipeline {

    fun create(device: VulkanDevice, key: VulkanPipelineKey, vertex: Long, fragment: Long, layout: Long): Long {
        return create(device, key, layout, mapOf(VK_SHADER_STAGE_VERTEX_BIT to vertex, VK_SHADER_STAGE_FRAGMENT_BIT to fragment))
    }

    fun create(device: VulkanDevice, key: VulkanPipelineKey, layout: Long, modules: Map<Int, Long>): Long {
        MemoryStack.stackPush().use { stack ->
            val state = key.state
            val stages = shaderStages(stack, modules)
            val mesh = VK_SHADER_STAGE_VERTEX_BIT !in modules
            val patches = org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_TESSELLATION_CONTROL_BIT in modules
            val topology = if (patches) org.lwjgl.vulkan.VK10.VK_PRIMITIVE_TOPOLOGY_PATCH_LIST else key.mode.nativeValue()
            val input = if (mesh) null else vertexInput(stack, device, key.vertices)
            val assembly = if (mesh) null else VkPipelineInputAssemblyStateCreateInfo.calloc(stack).`sType$Default`().topology(topology)
            val viewport = VkPipelineViewportStateCreateInfo.calloc(stack).`sType$Default`().viewportCount(1).scissorCount(1)
            val raster = VkPipelineRasterizationStateCreateInfo.calloc(stack).`sType$Default`()
                .rasterizerDiscardEnable(state.raster.discard)
                .polygonMode(state.raster.polygonMode.nativeValue())
                .cullMode(state.cull.nativeValue())
                .frontFace(VK_FRONT_FACE_CLOCKWISE)
                .lineWidth(1f)
            val samples = VkPipelineMultisampleStateCreateInfo.calloc(stack).`sType$Default`()
                .rasterizationSamples(key.pass.config.samples)
                .alphaToCoverageEnable(state.raster.alphaToCoverage)

            val depth = VkPipelineDepthStencilStateCreateInfo.calloc(stack).`sType$Default`()
                .depthTestEnable(key.pass.depth && state.depth.testEnabled)
                .depthWriteEnable(key.pass.depth && state.depth.writeEnabled)
                .depthCompareOp(state.depth.comparison.nativeValue())
                .stencilTestEnable(key.pass.depth && state.stencil.enabled)
            depth.front()
                .compareOp(state.stencil.comparison.nativeValue())
                .failOp(state.stencil.stencilFail.nativeValue())
                .depthFailOp(state.stencil.depthFail.nativeValue())
                .passOp(state.stencil.pass.nativeValue())
            depth.back().set(depth.front())

            val blend = colorBlend(stack, state, key.pass.config.colors)

            val dynamic = VkPipelineDynamicStateCreateInfo.calloc(stack).`sType$Default`().pDynamicStates(
                stack.ints(
                    VK_DYNAMIC_STATE_VIEWPORT, VK_DYNAMIC_STATE_SCISSOR, VK_DYNAMIC_STATE_STENCIL_REFERENCE,
                    VK_DYNAMIC_STATE_STENCIL_COMPARE_MASK, VK_DYNAMIC_STATE_STENCIL_WRITE_MASK
                )
            )
            val info = VkGraphicsPipelineCreateInfo.calloc(1, stack).`sType$Default`()
                .pStages(stages)
                .pVertexInputState(input)
                .pInputAssemblyState(assembly)
                .pViewportState(viewport)
                .pRasterizationState(raster)
                .pMultisampleState(samples)
                .pDepthStencilState(depth)
                .pColorBlendState(blend)
                .pDynamicState(dynamic)
                .layout(layout)
                .renderPass(key.pass.handle)

            if (patches) {
                info.pTessellationState(VkPipelineTessellationStateCreateInfo.calloc(stack).`sType$Default`().patchControlPoints(3))
            }

            val result = stack.mallocLong(1)
            vkCheck(vkCreateGraphicsPipelines(device.handle, VK_NULL_HANDLE, info, null, result), "Create graphics pipeline")
            return result[0]
        }
    }

    private fun shaderStages(stack: MemoryStack, modules: Map<Int, Long>): VkPipelineShaderStageCreateInfo.Buffer {
        val main = stack.UTF8("main")
        val stages = VkPipelineShaderStageCreateInfo.calloc(modules.size, stack)
        modules.entries.forEachIndexed { index, (kind, shader) ->
            stages[index].`sType$Default`().stage(kind).module(shader).pName(main)
        }
        return stages
    }

    private fun colorBlend(stack: MemoryStack, state: VulkanState, count: Int): VkPipelineColorBlendStateCreateInfo {
        val color = VkPipelineColorBlendAttachmentState.calloc(count, stack)
            .colorWriteMask(state.mask.bits())
            .blendEnable(state.blend.enabled)
            .srcColorBlendFactor(state.blend.sourceColor.nativeValue())
            .dstColorBlendFactor(state.blend.destinationColor.nativeValue())
            .srcAlphaBlendFactor(state.blend.sourceAlpha.nativeValue())
            .dstAlphaBlendFactor(state.blend.destinationAlpha.nativeValue())
            .colorBlendOp(state.blend.colorEquation.nativeValue())
            .alphaBlendOp(state.blend.alphaEquation.nativeValue())
        for (i in 1 until count) color[i].set(color[0])
        return VkPipelineColorBlendStateCreateInfo.calloc(stack).`sType$Default`()
            .logicOpEnable(state.raster.logicOperation)
            .logicOp(VK_LOGIC_OP_COPY)
            .pAttachments(color)
    }

    private fun vertexInput(stack: MemoryStack, device: VulkanDevice, layout: VulkanVertexLayout): VkPipelineVertexInputStateCreateInfo {
        val info = VkPipelineVertexInputStateCreateInfo.calloc(stack).`sType$Default`()
        if (layout.attributes.isEmpty()) return info

        val binding = VkVertexInputBindingDescription.calloc(layout.bindings.size, stack)
        layout.bindings.forEachIndexed { index, stream ->
            val rate = if (stream.instanced) VK_VERTEX_INPUT_RATE_INSTANCE else VK_VERTEX_INPUT_RATE_VERTEX
            binding[index].binding(index).stride(stream.stride).inputRate(rate)
        }
        val attributes = VkVertexInputAttributeDescription.calloc(layout.attributes.size, stack)
        val properties = VkFormatProperties.calloc(stack)

        layout.attributes.forEachIndexed { index, attribute ->
            vkGetPhysicalDeviceFormatProperties(device.physical.handle, attribute.format, properties)
            require(properties.bufferFeatures() and VK_FORMAT_FEATURE_VERTEX_BUFFER_BIT != 0) {
                "Unsupported vertex format at location ${attribute.location}"
            }
            attributes[index].binding(attribute.binding).location(attribute.location).format(attribute.format).offset(attribute.offset)
        }
        return info.pVertexBindingDescriptions(binding).pVertexAttributeDescriptions(attributes)
    }
}

private fun ColorWriteMask.bits(): Int {
    var mask = 0
    if (red) mask = mask or VK_COLOR_COMPONENT_R_BIT
    if (green) mask = mask or VK_COLOR_COMPONENT_G_BIT
    if (blue) mask = mask or VK_COLOR_COMPONENT_B_BIT
    if (alpha) mask = mask or VK_COLOR_COMPONENT_A_BIT
    return mask
}

private fun DrawerMode.nativeValue(): Int = when (this) {
    DrawerMode.LINES -> VK_PRIMITIVE_TOPOLOGY_LINE_LIST
    DrawerMode.LINE_STRIP -> VK_PRIMITIVE_TOPOLOGY_LINE_STRIP
    DrawerMode.TRIANGLES -> VK_PRIMITIVE_TOPOLOGY_TRIANGLE_LIST
    DrawerMode.TRIANGLE_STRIP -> VK_PRIMITIVE_TOPOLOGY_TRIANGLE_STRIP
    DrawerMode.TRIANGLE_FAN -> VK_PRIMITIVE_TOPOLOGY_TRIANGLE_FAN
}

private fun CullMode.nativeValue(): Int = when (this) {
    CullMode.NONE -> VK_CULL_MODE_NONE
    CullMode.FRONT -> VK_CULL_MODE_FRONT_BIT
    CullMode.BACK -> VK_CULL_MODE_BACK_BIT
    CullMode.FRONT_AND_BACK -> VK_CULL_MODE_FRONT_AND_BACK
}

private fun PolygonMode.nativeValue(): Int = when (this) {
    PolygonMode.FILL -> VK_POLYGON_MODE_FILL
    PolygonMode.LINE -> VK_POLYGON_MODE_LINE
    PolygonMode.POINT -> VK_POLYGON_MODE_POINT
}

private fun CompareFunction.nativeValue(): Int = when (this) {
    CompareFunction.NEVER -> VK_COMPARE_OP_NEVER
    CompareFunction.LESS -> VK_COMPARE_OP_LESS
    CompareFunction.EQUAL -> VK_COMPARE_OP_EQUAL
    CompareFunction.LESS_OR_EQUAL -> VK_COMPARE_OP_LESS_OR_EQUAL
    CompareFunction.GREATER -> VK_COMPARE_OP_GREATER
    CompareFunction.NOT_EQUAL -> VK_COMPARE_OP_NOT_EQUAL
    CompareFunction.GREATER_OR_EQUAL -> VK_COMPARE_OP_GREATER_OR_EQUAL
    CompareFunction.ALWAYS -> VK_COMPARE_OP_ALWAYS
}

private fun BlendFactor.nativeValue(): Int = when (this) {
    BlendFactor.ZERO -> VK_BLEND_FACTOR_ZERO
    BlendFactor.ONE -> VK_BLEND_FACTOR_ONE
    BlendFactor.SOURCE_COLOR -> VK_BLEND_FACTOR_SRC_COLOR
    BlendFactor.ONE_MINUS_SOURCE_COLOR -> VK_BLEND_FACTOR_ONE_MINUS_SRC_COLOR
    BlendFactor.DESTINATION_COLOR -> VK_BLEND_FACTOR_DST_COLOR
    BlendFactor.ONE_MINUS_DESTINATION_COLOR -> VK_BLEND_FACTOR_ONE_MINUS_DST_COLOR
    BlendFactor.SOURCE_ALPHA -> VK_BLEND_FACTOR_SRC_ALPHA
    BlendFactor.ONE_MINUS_SOURCE_ALPHA -> VK_BLEND_FACTOR_ONE_MINUS_SRC_ALPHA
    BlendFactor.DESTINATION_ALPHA -> VK_BLEND_FACTOR_DST_ALPHA
    BlendFactor.ONE_MINUS_DESTINATION_ALPHA -> VK_BLEND_FACTOR_ONE_MINUS_DST_ALPHA
}

private fun BlendEquation.nativeValue(): Int = when (this) {
    BlendEquation.ADD -> VK_BLEND_OP_ADD
    BlendEquation.SUBTRACT -> VK_BLEND_OP_SUBTRACT
    BlendEquation.REVERSE_SUBTRACT -> VK_BLEND_OP_REVERSE_SUBTRACT
    BlendEquation.MIN -> VK_BLEND_OP_MIN
    BlendEquation.MAX -> VK_BLEND_OP_MAX
}

private fun StencilOperation.nativeValue(): Int = when (this) {
    StencilOperation.KEEP -> VK_STENCIL_OP_KEEP
    StencilOperation.ZERO -> VK_STENCIL_OP_ZERO
    StencilOperation.REPLACE -> VK_STENCIL_OP_REPLACE
    StencilOperation.INCREMENT_CLAMP -> VK_STENCIL_OP_INCREMENT_AND_CLAMP
    StencilOperation.DECREMENT_CLAMP -> VK_STENCIL_OP_DECREMENT_AND_CLAMP
    StencilOperation.INVERT -> VK_STENCIL_OP_INVERT
    StencilOperation.INCREMENT_WRAP -> VK_STENCIL_OP_INCREMENT_AND_WRAP
    StencilOperation.DECREMENT_WRAP -> VK_STENCIL_OP_DECREMENT_AND_WRAP
}
