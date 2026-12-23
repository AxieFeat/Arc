package arc.gl.graphics

import arc.graphics.Attachment
import arc.graphics.PixelFormat
import arc.graphics.TargetStorage
import org.lwjgl.opengl.GL.getCapabilities
import org.lwjgl.opengl.GL45C.glBlitNamedFramebuffer
import org.lwjgl.opengl.GL33C as GL

internal class GlAttachments(config: Attachment) : TargetStorage(config) {

    override fun active(framebuffer: Int) = GL.glGetInteger(GL.GL_DRAW_FRAMEBUFFER_BINDING) == framebuffer ||
            GL.glGetInteger(GL.GL_READ_FRAMEBUFFER_BINDING) == framebuffer

    override fun allocate(next: Allocation) {
        withFramebufferBindings {
            val texture = GL.glGetInteger(GL.GL_TEXTURE_BINDING_2D)
            val unpackBuffer = GL.glGetInteger(GL.GL_PIXEL_UNPACK_BUFFER_BINDING)
            try {
                if (unpackBuffer != 0) GL.glBindBuffer(GL.GL_PIXEL_UNPACK_BUFFER, 0)
                allocateTextures(next)
                next.draw = next.resolved
                if (config.samples > 1) allocateMultisample(next)
            } finally {
                if (unpackBuffer != 0) GL.glBindBuffer(GL.GL_PIXEL_UNPACK_BUFFER, unpackBuffer)
                GL.glBindTexture(GL.GL_TEXTURE_2D, texture)
            }
        }
    }

    private fun allocateTextures(next: Allocation) {
        next.resolved = GL.glGenFramebuffers()
        GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, next.resolved)
        for (index in next.colors.indices) {
            next.colors[index] = GL.glGenTextures()
            attach(next, next.colors[index], GL.GL_COLOR_ATTACHMENT0 + index)
        }
        if (next.colors.size > 1) GL.glDrawBuffers(IntArray(next.colors.size) { GL.GL_COLOR_ATTACHMENT0 + it })
        if (config.depthStencil) {
            next.depth = GL.glGenTextures()
            attach(next, next.depth, GL.GL_DEPTH_STENCIL_ATTACHMENT)
        }
        checkComplete()
    }

    private fun allocateMultisample(next: Allocation) {
        val renderbuffer = GL.glGetInteger(GL.GL_RENDERBUFFER_BINDING)
        try {
            next.draw = GL.glGenFramebuffers()
            GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, next.draw)
            next.colorBuffer = GL.glGenRenderbuffers()
            multisample(next, next.colorBuffer, GL.GL_COLOR_ATTACHMENT0, GL.GL_RGBA8)
            if (config.depthStencil) {
                next.depthBuffer = GL.glGenRenderbuffers()
                multisample(next, next.depthBuffer, GL.GL_DEPTH_STENCIL_ATTACHMENT, GL.GL_DEPTH24_STENCIL8)
            }
            checkComplete()
        } finally {
            GL.glBindRenderbuffer(GL.GL_RENDERBUFFER, renderbuffer)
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

    private fun multisample(next: Allocation, id: Int, slot: Int, format: Int) {
        GL.glBindRenderbuffer(GL.GL_RENDERBUFFER, id)
        GL.glRenderbufferStorageMultisample(GL.GL_RENDERBUFFER, config.samples, format, next.width, next.height)
        GL.glFramebufferRenderbuffer(GL.GL_FRAMEBUFFER, slot, GL.GL_RENDERBUFFER, id)
    }

    override fun resolve(source: Allocation) {
        val capabilities = getCapabilities()
        val indexed = capabilities.OpenGL41 || capabilities.GL_ARB_viewport_array
        val clipped = if (indexed) GL.glIsEnabledi(GL.GL_SCISSOR_TEST, 0) else GL.glIsEnabled(GL.GL_SCISSOR_TEST)
        try {
            if (clipped) {
                if (indexed) GL.glDisablei(GL.GL_SCISSOR_TEST, 0) else GL.glDisable(GL.GL_SCISSOR_TEST)
            }
            resolveColor(source, capabilities.OpenGL45 || capabilities.GL_ARB_direct_state_access)
        } finally {
            if (clipped) {
                if (indexed) GL.glEnablei(GL.GL_SCISSOR_TEST, 0) else GL.glEnable(GL.GL_SCISSOR_TEST)
            }
        }
    }

    private fun resolveColor(source: Allocation, named: Boolean) {
        // READ_BUFFER cannot be queried by framebuffer name, even on core 4.5; its original selection belongs to the host.
        val read = GL.glGetInteger(GL.GL_READ_FRAMEBUFFER_BINDING)
        val draw = if (named) 0 else GL.glGetInteger(GL.GL_DRAW_FRAMEBUFFER_BINDING)
        try {
            GL.glBindFramebuffer(GL.GL_READ_FRAMEBUFFER, source.draw)
            if (!named) GL.glBindFramebuffer(GL.GL_DRAW_FRAMEBUFFER, source.resolved)
            source.withReadSelection(GL.glGetInteger(GL.GL_READ_BUFFER), GL.GL_COLOR_ATTACHMENT0, GL::glReadBuffer) {
                var mask = GL.GL_COLOR_BUFFER_BIT
                if (config.depthStencil) mask = mask or GL.GL_DEPTH_BUFFER_BIT or GL.GL_STENCIL_BUFFER_BIT
                val width = source.width
                val height = source.height
                if (named) {
                    glBlitNamedFramebuffer(source.draw, source.resolved, 0, 0, width, height, 0, 0, width, height, mask, GL.GL_NEAREST)
                } else {
                    GL.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height, mask, GL.GL_NEAREST)
                }
            }
        } finally {
            if (!named) GL.glBindFramebuffer(GL.GL_DRAW_FRAMEBUFFER, draw)
            GL.glBindFramebuffer(GL.GL_READ_FRAMEBUFFER, read)
        }
    }

    private inline fun withFramebufferBindings(block: () -> Unit) {
        val draw = GL.glGetInteger(GL.GL_DRAW_FRAMEBUFFER_BINDING)
        val read = GL.glGetInteger(GL.GL_READ_FRAMEBUFFER_BINDING)
        try {
            block()
        } finally {
            GL.glBindFramebuffer(GL.GL_DRAW_FRAMEBUFFER, draw)
            GL.glBindFramebuffer(GL.GL_READ_FRAMEBUFFER, read)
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
