package arc.gles.graphics

import arc.gles.texture.GlesTextureBinding
import arc.graphics.Attachment
import arc.graphics.RenderTarget
import arc.texture.Texture
import org.lwjgl.opengles.GLES30 as GL

internal class GlesRenderTarget(config: Attachment) : GlesContextResource(), RenderTarget {

    private val buffers = GlesAttachments(config)
    private var closed = false
    private val owner = Thread.currentThread()
    private val colors = List(config.colors) { view(it) }
    override val depthStencil = config.depthStencil
    override val colorTexture get() = colors.first()
    override val depthTexture = if (depthStencil) view(-1) else null
    override var width = 0
        private set
    override var height = 0
        private set

    init {
        resize(config.width, config.height)
    }

    override fun colorTexture(index: Int) = colors[index]

    private fun view(index: Int): Texture = object : GlesTextureBinding {

        override val resourceGeneration get() = this@GlesRenderTarget.resourceGeneration

        override fun checkedId(): Int {
            checkOpen()
            return buffers.attachment(index)
        }

        // A borrowed view never destroys its owning target.
        override fun cleanup() = Unit
    }

    fun bind() {
        checkOpen()
        GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, buffers.framebuffer())
    }

    override fun resize(width: Int, height: Int): Boolean {
        checkOpen()
        if (!buffers.resizeStorage(width, height, GL.glGetInteger(GL.GL_MAX_TEXTURE_SIZE))) return false
        this.width = width
        this.height = height
        return true
    }

    override fun cleanup() {
        if (closed) return
        if (isCurrentContext()) buffers.destroyStorage()
        closed = true
    }

    private fun checkOpen() {
        requireCurrentContext()
        check(Thread.currentThread() === owner) { "Render target operations require its creating thread" }
        check(!closed) { "Render target is closed" }
    }
}
