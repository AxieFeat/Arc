package arc.gl

import arc.Application
import arc.ApplicationBackend
import arc.DriverApplication
import arc.DriverLifetime
import arc.gl.graphics.GlContextIdentity
import arc.gl.graphics.GlRenderContext
import arc.graphics.RenderContext
import arc.graphics.RgbaImage
import arc.window.ContextWindow
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11.GL_FRONT
import org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT
import org.lwjgl.opengl.GL11.GL_PACK_ROW_LENGTH
import org.lwjgl.opengl.GL11.GL_PACK_SKIP_PIXELS
import org.lwjgl.opengl.GL11.GL_PACK_SKIP_ROWS
import org.lwjgl.opengl.GL11.GL_READ_BUFFER
import org.lwjgl.opengl.GL11.GL_RGBA
import org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE
import org.lwjgl.opengl.GL11.glGetInteger
import org.lwjgl.opengl.GL11.glPixelStorei
import org.lwjgl.opengl.GL11.glReadBuffer
import org.lwjgl.opengl.GL11.glReadPixels
import org.lwjgl.opengl.GL15.glBindBuffer
import org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER
import org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER
import org.lwjgl.opengl.GL30.glBindFramebuffer
import org.lwjgl.system.MemoryUtil

internal object GlApplication : DriverApplication<ContextWindow>(ContextWindow::class) {

    override val logger: KLogger = KotlinLogging.logger {}

    override val backend: ApplicationBackend = GlApplicationBackend

    private var _renderSystem: GlRenderContext? = null

    override val renderContext: RenderContext
        get() = checkNotNull(_renderSystem) {
            "RenderSystem is not initialized yet. Accessing it before Application.init() is not allowed."
        }

    override fun initialize(lifetime: DriverLifetime) {
        val external = window.externalContext
        val capabilities = if (external) {
            GL.getCapabilities()
        } else {
            GL.createCapabilities().also { installed ->
                lifetime.defer { if (GlContextIdentity.installed() === installed) GL.setCapabilities(null) }
            }
        }
        val state = checkNotNull(GlContextIdentity.state())

        _renderSystem = GlRenderContext
        lifetime.defer { _renderSystem = null }
        lifetime.defer {
            if (GlContextIdentity.installed() === capabilities) {
                GlRenderContext.releaseCurrent(state)
            } else if (!external) {
                // Destroying the owned window reclaims its GL names; never delete them in a different context.
                GlContextIdentity.abandon(capabilities, state)
            } else {
                error("Make the hosted context current before closing, or release its Arc resources explicitly")
            }
        }
    }

    override fun captureFrame(): RgbaImage {
        val width = window.width
        val height = window.height
        val buffer = MemoryUtil.memAlloc(RgbaImage.byteCount(width, height))
        try {
            renderContext.beginScopedPass(emptySet()).use {
                glBindFramebuffer(GL_READ_FRAMEBUFFER, 0)
                glBindBuffer(GL_PIXEL_PACK_BUFFER, 0)
                glPixelStorei(GL_PACK_ALIGNMENT, 1)
                glPixelStorei(GL_PACK_ROW_LENGTH, 0)
                glPixelStorei(GL_PACK_SKIP_ROWS, 0)
                glPixelStorei(GL_PACK_SKIP_PIXELS, 0)

                val previous = glGetInteger(GL_READ_BUFFER)
                try {
                    glReadBuffer(GL_FRONT)
                    glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, buffer)
                } finally {
                    glReadBuffer(previous)
                }
            }
            return copyFrame(width, height, buffer)
        } finally {
            MemoryUtil.memFree(buffer)
        }
    }

    internal object Provider : Application.Provider {

        override fun provide(): Application {
            return GlApplication
        }
    }
}
