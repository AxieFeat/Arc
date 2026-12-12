package arc.vk.graphics

import arc.graphics.RenderTarget
import arc.texture.EmptyTexture
import arc.vk.device.VulkanImage
import arc.vk.texture.VkSampledTexture
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL

internal class VkRenderTarget(
    width: Int,
    height: Int,
    override val depthStencil: Boolean
) : VkResource(), RenderTarget {

    var attachments = create(width, height)
        private set

    override val width get() = attachments.width
    override val height get() = attachments.height
    override val colorTexture = object : VkSampledTexture {

        override val repeat = false
        override val resourceGeneration get() = this@VkRenderTarget.resourceGeneration

        override fun bind() {
            checkOpen()
            context.texture = this
        }

        override fun unbind() {
            checkOpen()
            context.texture = EmptyTexture
        }

        override fun prepare(): VulkanImage {
            checkOpen()
            check(context.target !== this@VkRenderTarget) { "A render target cannot sample its own color attachment" }
            val image = attachments.color
            if (!image.sampleable) {
                context.endPass()
                image.transition(context.frame.command, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
            }
            return image
        }

        // The target owns the attachment.
        override fun cleanup() = Unit
    }

    init {
        device.track(this)
    }

    override fun resize(width: Int, height: Int): Boolean {
        checkOpen()
        if (width == this.width && height == this.height) return false
        check(!context.isBound(this)) { "Unbind the render target before resizing it" }

        val old = attachments
        attachments = create(width, height)
        device.defer(old::cleanup)
        return true
    }

    private fun create(width: Int, height: Int): VulkanAttachments {
        val maximum = checkNotNull(context.capabilities.maxTextureDimension)
        require(width in 1..maximum && height in 1..maximum) { "Target dimensions must be in 1..$maximum" }
        return VulkanAttachments(device, context.pass(depthStencil), width, height)
    }

    override fun destroy() {
        attachments.cleanup()
    }
}
