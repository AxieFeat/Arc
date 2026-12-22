package arc.vk.graphics

import arc.vk.device.VulkanDevice
import arc.vk.graphics.vertex.VulkanVertexLayout
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_SCISSOR
import org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_STENCIL_COMPARE_MASK
import org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_STENCIL_REFERENCE
import org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_STENCIL_WRITE_MASK
import org.lwjgl.vulkan.VK10.VK_DYNAMIC_STATE_VIEWPORT
import org.lwjgl.vulkan.VK10.VK_FORMAT_FEATURE_VERTEX_BUFFER_BIT
import org.lwjgl.vulkan.VK10.VK_FRONT_FACE_CLOCKWISE
import org.lwjgl.vulkan.VK10.VK_LOGIC_OP_COPY
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE
import org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_FRAGMENT_BIT
import org.lwjgl.vulkan.VK10.VK_SHADER_STAGE_VERTEX_BIT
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
            if (!mesh) device.physical.profile.portability?.requireTopology(topology)
            val input = if (mesh) null else vertexInput(stack, device, key.vertices)
            val assembly = if (mesh) null else VkPipelineInputAssemblyStateCreateInfo.calloc(stack).`sType$Default`().topology(topology)
            val viewport = VkPipelineViewportStateCreateInfo.calloc(stack).`sType$Default`().viewportCount(1).scissorCount(1)
            val raster = rasterization(stack, device, state)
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

    private fun rasterization(stack: MemoryStack, device: VulkanDevice, state: VulkanState): VkPipelineRasterizationStateCreateInfo {
        val mode = state.raster.polygonMode.nativeValue()
        device.physical.profile.portability?.requirePolygonMode(mode, state.raster.discard)
        return VkPipelineRasterizationStateCreateInfo.calloc(stack).`sType$Default`()
            .rasterizerDiscardEnable(state.raster.discard)
            .polygonMode(mode)
            .cullMode(state.cull.nativeValue())
            .frontFace(VK_FRONT_FACE_CLOCKWISE)
            .lineWidth(1f)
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
        for (i in 1 until count) {
            color[i].set(color[0])
        }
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
            device.physical.profile.portability?.requireStride(stream.index, stream.stride)
            val rate = if (stream.instanced) VK_VERTEX_INPUT_RATE_INSTANCE else VK_VERTEX_INPUT_RATE_VERTEX
            binding[index].binding(stream.index).stride(stream.stride).inputRate(rate)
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
