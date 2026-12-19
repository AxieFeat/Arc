package arc.vk.graphics

import arc.graphics.PixelRect
import arc.util.pattern.Cleanable
import arc.vk.device.VulkanDevice
import arc.vk.device.VulkanImage
import arc.vk.util.VkUtils.vkCheck
import org.lwjgl.system.MemoryStack
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_DEPTH_STENCIL_ATTACHMENT_OPTIMAL
import org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_DEPTH_STENCIL_ATTACHMENT_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_SAMPLED_BIT
import org.lwjgl.vulkan.VK10.VK_IMAGE_USAGE_TRANSFER_SRC_BIT
import org.lwjgl.vulkan.VK10.VK_SUBPASS_CONTENTS_INLINE
import org.lwjgl.vulkan.VK10.vkCmdBeginRenderPass
import org.lwjgl.vulkan.VK10.vkCreateFramebuffer
import org.lwjgl.vulkan.VK10.vkDestroyFramebuffer
import org.lwjgl.vulkan.VkClearValue
import org.lwjgl.vulkan.VkCommandBuffer
import org.lwjgl.vulkan.VkFramebufferCreateInfo
import org.lwjgl.vulkan.VkRenderPassBeginInfo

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
                    for (i in 0..3) {
                        values[output].color().float32(i, clear[i])
                    }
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
