package arc.gles.graphics

import arc.gles.texture.GlesTextureBinding
import arc.graphics.Attachment
import arc.graphics.PixelFormat
import arc.graphics.RenderTarget
import arc.graphics.TargetStorage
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

private class GlesAttachments(config: Attachment) : TargetStorage(config) {

    override fun active(framebuffer: Int) = GL.glGetInteger(GL.GL_DRAW_FRAMEBUFFER_BINDING) == framebuffer ||
            GL.glGetInteger(GL.GL_READ_FRAMEBUFFER_BINDING) == framebuffer

    override fun allocate(next: Allocation) {
        GlesRenderContext.beginScopedPass(setOf(0)).use {
            next.resolved = GL.glGenFramebuffers()
            GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, next.resolved)
            GL.glActiveTexture(GL.GL_TEXTURE0)
            GL.glBindBuffer(GL.GL_PIXEL_UNPACK_BUFFER, 0)
            for (i in next.colors.indices) {
                next.colors[i] = GL.glGenTextures()
                attach(next, next.colors[i], GL.GL_COLOR_ATTACHMENT0 + i)
            }
            if (next.colors.size > 1) GL.glDrawBuffers(IntArray(next.colors.size) { GL.GL_COLOR_ATTACHMENT0 + it })
            if (config.depthStencil) {
                next.depth = GL.glGenTextures()
                attach(next, next.depth, GL.GL_DEPTH_STENCIL_ATTACHMENT)
            }
            checkComplete()
            next.draw = next.resolved
            if (config.samples > 1) {
                next.draw = GL.glGenFramebuffers()
                GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, next.draw)
                next.colorBuffer = multisample(next, GL.GL_COLOR_ATTACHMENT0, GL.GL_RGBA8)
                if (config.depthStencil) next.depthBuffer = multisample(next, GL.GL_DEPTH_STENCIL_ATTACHMENT, GL.GL_DEPTH24_STENCIL8)
                checkComplete()
            }
        }
    }

    private fun checkComplete() {
        check(GL.glCheckFramebufferStatus(GL.GL_FRAMEBUFFER) == GL.GL_FRAMEBUFFER_COMPLETE) { "Incomplete render target" }
    }

    private fun attach(next: Allocation, id: Int, slot: Int) {
        val depth = slot == GL.GL_DEPTH_STENCIL_ATTACHMENT
        val hdr = config.format == PixelFormat.RGBA16F
        val format = if (depth) GL.GL_DEPTH24_STENCIL8 else if (hdr) GL.GL_RGBA16F else GL.GL_RGBA8
        val type = if (depth) GL.GL_UNSIGNED_INT_24_8 else if (hdr) GL.GL_HALF_FLOAT else GL.GL_UNSIGNED_BYTE
        val filter = if (depth) GL.GL_NEAREST else GL.GL_LINEAR
        val target = GL.GL_TEXTURE_2D
        GL.glBindTexture(target, id)
        GL.glTexImage2D(target, 0, format, next.width, next.height, 0, if (depth) GL.GL_DEPTH_STENCIL else GL.GL_RGBA, type, 0L)
        GL.glTexParameteri(target, GL.GL_TEXTURE_MIN_FILTER, filter)
        GL.glTexParameteri(target, GL.GL_TEXTURE_MAG_FILTER, filter)
        GL.glTexParameteri(target, GL.GL_TEXTURE_WRAP_S, GL.GL_CLAMP_TO_EDGE)
        GL.glTexParameteri(target, GL.GL_TEXTURE_WRAP_T, GL.GL_CLAMP_TO_EDGE)
        GL.glFramebufferTexture2D(GL.GL_FRAMEBUFFER, slot, target, id, 0)
    }

    private fun multisample(next: Allocation, slot: Int, format: Int): Int {
        val id = GL.glGenRenderbuffers()
        GL.glBindRenderbuffer(GL.GL_RENDERBUFFER, id)
        GL.glRenderbufferStorageMultisample(GL.GL_RENDERBUFFER, config.samples, format, next.width, next.height)
        GL.glFramebufferRenderbuffer(GL.GL_FRAMEBUFFER, slot, GL.GL_RENDERBUFFER, id)
        return id
    }

    override fun resolve(source: Allocation) {
        GlesRenderContext.beginScopedPass(emptySet()).use {
            GL.glBindFramebuffer(GL.GL_READ_FRAMEBUFFER, source.draw)
            GL.glBindFramebuffer(GL.GL_DRAW_FRAMEBUFFER, source.resolved)
            var mask = GL.GL_COLOR_BUFFER_BIT
            if (config.depthStencil) mask = mask or GL.GL_DEPTH_BUFFER_BIT or GL.GL_STENCIL_BUFFER_BIT
            GL.glBlitFramebuffer(0, 0, source.width, source.height, 0, 0, source.width, source.height, mask, GL.GL_NEAREST)
        }
    }

    override fun release(old: Allocation) {
        if (old.draw != old.resolved) GL.glDeleteFramebuffers(old.draw)
        GL.glDeleteFramebuffers(old.resolved)
        old.colors.forEach { GL.glDeleteTextures(it) }
        GL.glDeleteTextures(old.depth)
        GL.glDeleteRenderbuffers(old.colorBuffer)
        GL.glDeleteRenderbuffers(old.depthBuffer)
    }
}
