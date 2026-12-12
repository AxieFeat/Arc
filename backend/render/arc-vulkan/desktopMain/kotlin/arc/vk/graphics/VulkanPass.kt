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
import org.lwjgl.vulkan.VkAttachmentDescription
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
internal class VulkanPass(private val device: VulkanDevice, val depth: Boolean, clear: Boolean = false) : Cleanable {

    val handle: Long

    init {
        MemoryStack.stackPush().use { stack ->
            val load = if (clear) VK_ATTACHMENT_LOAD_OP_CLEAR else VK_ATTACHMENT_LOAD_OP_LOAD
            val attachments = VkAttachmentDescription.calloc(if (depth) 2 else 1, stack)
            attachments[0].format(VK_FORMAT_R8G8B8A8_UNORM)
                .samples(VK_SAMPLE_COUNT_1_BIT)
                .loadOp(load)
                .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                .initialLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
                .finalLayout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)

            val color = VkAttachmentReference.calloc(1, stack)
                .attachment(0)
                .layout(VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
            val subpass = VkSubpassDescription.calloc(1, stack)
                .pipelineBindPoint(VK_PIPELINE_BIND_POINT_GRAPHICS)
                .colorAttachmentCount(1)
                .pColorAttachments(color)

            if (depth) {
                attachments[1].format(device.physical.depthFormat)
                    .samples(VK_SAMPLE_COUNT_1_BIT)
                    .loadOp(load)
                    .storeOp(VK_ATTACHMENT_STORE_OP_STORE)
                    .stencilLoadOp(VK_ATTACHMENT_LOAD_OP_LOAD)
                    .stencilStoreOp(VK_ATTACHMENT_STORE_OP_STORE)
                    .initialLayout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
                    .finalLayout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
                subpass.pDepthStencilAttachment(
                    VkAttachmentReference.calloc(stack).attachment(1).layout(VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)
                )
            }

            val info = VkRenderPassCreateInfo.calloc(stack).`sType$Default`()
                .pAttachments(attachments)
                .pSubpasses(subpass)
            val result = stack.mallocLong(1)
            vkCheck(vkCreateRenderPass(device.handle, info, null, result), "Create render pass")
            handle = result[0]
        }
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
    val color = VulkanImage(
        device, width, height,
        VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT or VK_IMAGE_USAGE_SAMPLED_BIT or VK_IMAGE_USAGE_TRANSFER_SRC_BIT
    )
    private var depth: VulkanImage? = null
    private val framebuffer: Long

    init {
        try {
            MemoryStack.stackPush().use { stack ->
                val views = stack.mallocLong(2).put(color.view)
                if (pass.depth) {
                    val image = VulkanImage(device, width, height, VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT, depth = true)
                    depth = image
                    views.put(image.view)
                }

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
            depth?.cleanup()
            color.cleanup()
            throw failure
        }
    }

    fun begin(command: VkCommandBuffer, renderPass: VulkanPass = pass, clear: FloatArray? = null) {
        color.transition(command, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
        depth?.transition(command, VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL)

        MemoryStack.stackPush().use { stack ->
            val info = VkRenderPassBeginInfo.calloc(stack).`sType$Default`()
                .renderPass(renderPass.handle)
                .framebuffer(framebuffer)
            info.renderArea().extent().set(width, height)
            if (clear != null) {
                val values = VkClearValue.calloc(if (pass.depth) 2 else 1, stack)
                for (i in 0..3) values[0].color().float32(i, clear[i])
                if (pass.depth) values[1].depthStencil().depth(1f)
                info.pClearValues(values)
            }
            vkCmdBeginRenderPass(command, info, VK_SUBPASS_CONTENTS_INLINE)
        }
    }

    override fun cleanup() {
        vkDestroyFramebuffer(device.handle, framebuffer, null)
        depth?.cleanup()
        color.cleanup()
    }
}
