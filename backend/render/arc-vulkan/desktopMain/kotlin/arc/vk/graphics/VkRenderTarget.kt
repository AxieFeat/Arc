package arc.vk.graphics

import arc.graphics.Attachment
import arc.graphics.PixelFormat
import arc.graphics.RenderTarget
import arc.texture.EmptyTexture
import arc.vk.device.VulkanImage
import arc.vk.texture.VkSampledTexture
import org.lwjgl.vulkan.VK10.VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL

internal class VkRenderTarget(config: Attachment) : VkResource(), RenderTarget {

    override val depthStencil = config.depthStencil
    private val format = PassFormat(depthStencil, config.format == PixelFormat.RGBA16F, config.colors, config.samples)
    var attachments = create(config.width, config.height)
        private set

    override val width get() = attachments.width
    override val height get() = attachments.height
    private val colors = List(config.colors) { view(it) }
    override val colorTexture get() = colors.first()
    override val depthTexture = if (depthStencil) view(-1) else null

    init {
        device.track(this)
    }

    override fun colorTexture(index: Int) = colors[index]

    private fun view(index: Int): VkSampledTexture = object : VkSampledTexture {

        override val repeat = false
        override val depth = index < 0
        override val resourceGeneration get() = this@VkRenderTarget.resourceGeneration

        override fun checkReadable() {
            checkOpen()
            check(context.target !== this@VkRenderTarget) { "Cannot read an active attachment" }
        }

        override fun bind() {
            checkReadable()
            context.texture = this
        }

        override fun unbind() {
            checkOpen()
            context.texture = EmptyTexture
        }

        override fun prepare(): VulkanImage {
            checkReadable()
            val image = if (depth) checkNotNull(attachments.depth) else attachments.colors[index]
            if (!image.sampleable) {
                context.endPass()
                image.transition(context.frame.command, VK_IMAGE_LAYOUT_SHADER_READ_ONLY_OPTIMAL)
            }
            return image
        }

        // The target owns the attachment.
        override fun cleanup() = Unit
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
        return VulkanAttachments(device, context.pass(format), width, height)
    }

    override fun destroy() {
        attachments.cleanup()
    }
}
