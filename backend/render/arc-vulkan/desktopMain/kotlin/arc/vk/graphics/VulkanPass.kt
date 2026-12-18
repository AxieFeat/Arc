package arc.vk.graphics

import arc.graphics.PixelRect
import arc.util.pattern.Cleanable
import arc.vk.device.VulkanDevice
import arc.vk.device.VulkanImage
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_ATTACHMENT_LOAD_OP_CLEAR
import org.lwjgl.vulkan.VK10.VK_ATTACHMENT_LOAD_OP_LOAD
import org.lwjgl.vulkan.VK10.VK_ATTACHMENT_STORE_OP_STORE
import org.lwjgl.vulkan.VK10.VK_FORMAT_R8G8B8A8_UNORM
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_SAMPLED_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT
import org.lwjgl.vulkan.VK10.VK_PIPELINE_BIND_POINT_GRAPHICS
import org.lwjgl.vulkan.VK10.VK_SAMPLE_COUNT_1_BIT
import org.lwjgl.vulkan.VK10.VK_SUBPASS_CONTENTS_INLINE
import org.lwjgl.vulkan.VK10.vkCmdBeginRenderPass
import org.lwjgl.vulkan.VK10.vkCreateFramebuffer
import org.lwjgl.vulkan.VK10.vkCreateRenderPass
import org.lwjgl.vulkan.VK10.vkDestroyFramebuffer
import org.lwjgl.vulkan.VK10.vkDestroyRenderPass
import org.lwjgl.vulkan.VK12 as VK
import org.lwjgl.vulkan.VkAttachmentDescription
import org.lwjgl.vulkan.VkAttachmentDescription2
import org.lwjgl.vulkan.VkAttachmentReference2
import org.lwjgl.vulkan.VkSubpassDescription2
import org.lwjgl.vulkan.VkSubpassDescriptionDepthStencilResolve
import org.lwjgl.vulkan.VkRenderPassCreateInfo2
import org.lwjgl.vulkan.VkAttachmentReference
import org.lwjgl.vulkan.VkClearValue
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkFramebufferCreateInfo
import org.lwjgl.vulkan.VkRenderPassBeginInfo
import org.lwjgl.vulkan.VkRenderPassCreateInfo
import org.lwjgl.vulkan.VkSubpassDescription

/**
 * All targets with the same attachments share their render pass and graphics pipelines.
 */
internal data class PassFormat(val depth: Boolean, val hdr: Boolean, val colors: Int, val samples: Int) {

    val count = if (depth) colors + 1 else colors
    val multisampled = samples > 1

    companion object {

        val SCREEN = PassFormat(depth = true, hdr = false, colors = 1, samples = 1)
    }
}

internal class VulkanPass(private val device: VulkanDevice, val config: PassFormat, clear: Boolean = false) : Cleanable {

    val depth get() = config.depth
    val format = if (config.hdr) VK.VK_FORMAT_R16G16B16A16_SFLOAT else VK_FORMAT_R8G8B8A8_UNORM
    private val load = if (clear) VK_ATTACHMENT_LOAD_OP_CLEAR else VK_ATTACHMENT_LOAD_OP_LOAD
    val handle = MemoryStack.stackPush().use { stack ->
        if (config.multisampled) createResolvePass(stack) else createPass(stack)
    }

    private fun createPass(stack: MemoryStack): Long {
        val attachments = VkAttachmentDescription.calloc(config.count, stack)
        val references = VkAttachmentReference.calloc(config.colors, stack)
        for (i in 0 until config.colors) {
            attachments[i].format(format)
                .samples(VK_SAMPLE_COUNT_1_BIT)
                .loadOp(load)
                .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                .initialLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                .finalLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
            references[i].attachment(i).layout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
        }

        val subpass = VkSubpassDescription.calloc(1, stack)
            .pipelineBindPoint(VK_PIPELINE_BIND_POINT_GRAPHICS)
            .colorAttachmentCount(config.colors)
            .pColorAttachments(references)
        if (depth) {
            attachments[config.colors].format(device.physical.depthFormat)
                .samples(VK_SAMPLE_COUNT_1_BIT)
                .loadOp(load)
                .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                .stencilLoadOp(VK_ATTACHMENT_LOAD_OP_LOAD)
                .stencilStoreOp(VK_ATTACHMENT_STORE_OP_STORE)
                .initialLayout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
                .finalLayout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
            val reference = VkAttachmentReference.calloc(stack)
                .attachment(config.colors)
                .layout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
            subpass.pDepthStencilAttachment(reference)
        }
        val info = VkRenderPassCreateInfo.calloc(stack).`sType$Default`()
            .pAttachments(attachments)
            .pSubpasses(subpass)
        val result = stack.mallocLong(1)
        vkCheck(vkCreateRenderPass(device.handle, info, null, result), "Create render pass")
        return result[0]
    }

    // Keep multisample data across scoped passes. Resolve to separate, single-sample views at pass end.
    private fun createResolvePass(stack: MemoryStack): Long {
        require(config.colors == 1 && !config.hdr)
        val attachments = VkAttachmentDescription2.calloc(config.count * 2, stack)
        for (i in 0 until attachments.capacity()) {
            val resolve = i >= config.count
            val stencil = i % config.count != 0
            val layout = if (stencil) VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL else VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL
            attachments[i].`sType$Default`()
                .format(if (stencil) device.physical.depthFormat else format)
                .samples(if (resolve) 1 else config.samples)
                .loadOp(if (resolve) VK.VK_ATTACHMENT_LOAD_OP_DONT_CARE else load)
                .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                .stencilLoadOp(if (resolve) VK.VK_ATTACHMENT_LOAD_OP_DONT_CARE else VK_ATTACHMENT_LOAD_OP_LOAD)
                .stencilStoreOp(VK_ATTACHMENT_STORE_OP_STORE)
                .initialLayout(layout)
                .finalLayout(layout)
        }

        fun color(index: Int) = VkAttachmentReference2.calloc(1, stack).`sType$Default`()
            .attachment(index)
            .layout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)

        val subpass = VkSubpassDescription2.calloc(1, stack).`sType$Default`()
            .pipelineBindPoint(VK_PIPELINE_BIND_POINT_GRAPHICS)
            .colorAttachmentCount(1)
            .pColorAttachments(color(0))
            .pResolveAttachments(color(config.count))

        if (depth) {
            fun reference(index: Int) = VkAttachmentReference2.calloc(stack).`sType$Default`()
                .attachment(index)
                .layout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)

            val resolve = VkSubpassDescriptionDepthStencilResolve.calloc(stack).`sType$Default`()
                .depthResolveMode(VK.VK_RESOLVE_MODE_SAMPLE_ZERO_BIT)
                .stencilResolveMode(VK.VK_RESOLVE_MODE_SAMPLE_ZERO_BIT)
                .pDepthStencilResolveAttachment(reference(config.count + 1))
            subpass.pDepthStencilAttachment(reference(1)).pNext(resolve.address())
        }
        val info = VkRenderPassCreateInfo2.calloc(stack).`sType$Default`()
            .pAttachments(attachments)
            .pSubpasses(subpass)
        val result = stack.mallocLong(1)
        vkCheck(VK.vkCreateRenderPass2(device.handle, info, null, result), "Create resolve pass")
        return result[0]
    }

    override fun cleanup() {
        vkDestroyRenderPass(device.handle, handle, null)
    }
}

internal class VulkanAttachments(
    private val device: VulkanDevice,
    val pass: VulkanPass,
    val width: Int,
    val height: Int
) : Cleanable {

    val bounds = PixelRect(0, 0, width, height)
    private val config = pass.config
    private val images = ArrayList<VulkanImage>()
    val colors: List<VulkanImage>
    val color get() = colors.first()
    val depth: VulkanImage?
    private val framebuffer: Long

    init {
        try {
            if (config.multisampled) {
                images.add(VulkanImage(device, width, height, VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT, samples = config.samples))
                if (pass.depth) {
                    val usage = VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT
                    images.add(VulkanImage(device, width, height, usage, samples = config.samples))
                }
            }

            val usage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT or VK_IMAGE_USAGE_SAMPLED_BIT or VK_IMAGE_USAGE_TRANSFER_SRC_BIT
            colors = List(config.colors) {
                VulkanImage(device, width, height, usage, colorFormat = pass.format).also(images::add)
            }
            depth = if (pass.depth) {
                val flags = VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT or VK_IMAGE_USAGE_SAMPLED_BIT
                VulkanImage(device, width, height, flags).also(images::add)
            } else null

            MemoryStack.stackPush().use { stack ->
                val views = stack.mallocLong(images.size)
                images.forEach { views.put(it.view) }
                val info = VkFramebufferCreateInfo.calloc(stack).`sType$Default`()
                    .renderPass(pass.handle)
                    .pAttachments(views.flip())
                    .width(width)
                    .height(height)
                    .layers(1)
                val result = stack.mallocLong(1)
                vkCheck(vkCreateFramebuffer(device.handle, info, null, result), "Create framebuffer")
                framebuffer = result[0]
            }
        } catch (failure: Throwable) {
            images.forEach { it.cleanup() }
            throw failure
        }
    }

    fun begin(command: VkCommandBuffer, renderPass: VulkanPass = pass, clear: FloatArray? = null) {
        for (image in images) {
            val layout = if (image.depth) VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL else VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL
            image.transition(command, layout)
        }

        MemoryStack.stackPush().use { stack ->
            val info = VkRenderPassBeginInfo.calloc(stack).`sType$Default`()
                .renderPass(renderPass.handle)
                .framebuffer(framebuffer)
            info.renderArea().extent().set(width, height)
            if (clear != null) {
                val values = VkClearValue.calloc(config.count, stack)
                for (output in colors.indices) {
                    for (i in 0..3) values[output].color().float32(i, clear[i])
                }
                if (pass.depth) values[config.colors].depthStencil().depth(1f)
                info.pClearValues(values)
            }
            vkCmdBeginRenderPass(command, info, VK_SUBPASS_CONTENTS_INLINE)
        }
    }

    override fun cleanup() {
        vkDestroyFramebuffer(device.handle, framebuffer, null)
        images.forEach { it.cleanup() }
    }
}
