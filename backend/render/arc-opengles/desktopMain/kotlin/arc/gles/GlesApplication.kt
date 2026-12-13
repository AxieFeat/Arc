package arc.gles

import arc.Application
import arc.ApplicationBackend
import arc.DriverApplication
import arc.DriverLifetime
import arc.gles.graphics.GlesRenderContext
import arc.graphics.RgbaImage
import arc.window.ContextWindow
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.opengles.GLES
import org.lwjgl.opengles.GLES20.GL_BACK
import org.lwjgl.opengles.GLES20.GL_FRAMEBUFFER
import org.lwjgl.opengles.GLES20.GL_FRAMEBUFFER_BINDING
import org.lwjgl.opengles.GLES20.GL_PACK_ALIGNMENT
import org.lwjgl.opengles.GLES20.GL_RGBA
import org.lwjgl.opengles.GLES20.GL_UNSIGNED_BYTE
import org.lwjgl.opengles.GLES20.glBindBuffer
import org.lwjgl.opengles.GLES20.glBindFramebuffer
import org.lwjgl.opengles.GLES20.glGetInteger
import org.lwjgl.opengles.GLES20.glPixelStorei
import org.lwjgl.opengles.GLES20.glReadPixels
import org.lwjgl.opengles.GLES30.GL_PACK_ROW_LENGTH
import org.lwjgl.opengles.GLES30.GL_PACK_SKIP_PIXELS
import org.lwjgl.opengles.GLES30.GL_PACK_SKIP_ROWS
import org.lwjgl.opengles.GLES30.GL_PIXEL_PACK_BUFFER
import org.lwjgl.opengles.GLES30.GL_READ_BUFFER
import org.lwjgl.opengles.GLES30.GL_READ_FRAMEBUFFER
import org.lwjgl.opengles.GLES30.glReadBuffer
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer

internal object GlesApplication : DriverApplication<ContextWindow>(ContextWindow::class) {

    override val logger: KLogger = KotlinLogging.logger {}

    override val backend: ApplicationBackend = GlesApplicationBackend

    private var _renderSystem: GlesRenderContext? = null

    override val renderContext: GlesRenderContext
        get() = checkNotNull(_renderSystem) {
            "RenderSystem is not initialized yet. Accessing it before Application.init() is not allowed."
        }

    override fun initialize(lifetime: DriverLifetime) {
        if (window.externalContext) {
            GLES.getCapabilities()
        } else {
            GLES.createCapabilities()
            lifetime.defer { GLES.setCapabilities(null) }
        }

        _renderSystem = GlesRenderContext
        lifetime.defer { _renderSystem = null }
        lifetime.defer { GlesRenderContext.releaseDevice() }
    }

    override fun captureFrame(): RgbaImage {
        val width = window.width
        val height = window.height
        val buffer = MemoryUtil.memAlloc(RgbaImage.byteCount(width, height))
        try {
            if (GLES.getCapabilities().GLES30) {
                readBackBuffer(width, height, buffer)
            } else {
                val framebuffer = glGetInteger(GL_FRAMEBUFFER_BINDING)
                val alignment = glGetInteger(GL_PACK_ALIGNMENT)
                try {
                    glBindFramebuffer(GL_FRAMEBUFFER, 0)
                    glPixelStorei(GL_PACK_ALIGNMENT, 1)
                    glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, buffer)
                } finally {
                    glPixelStorei(GL_PACK_ALIGNMENT, alignment)
                    glBindFramebuffer(GL_FRAMEBUFFER, framebuffer)
                }
            }
            return copyFrame(width, height, buffer)
        } finally {
            MemoryUtil.memFree(buffer)
        }
    }

    private fun readBackBuffer(width: Int, height: Int, buffer: ByteBuffer) {
        renderContext.beginScopedPass(emptySet()).use {
            glBindFramebuffer(GL_READ_FRAMEBUFFER, 0)
            glBindBuffer(GL_PIXEL_PACK_BUFFER, 0)
            glPixelStorei(GL_PACK_ALIGNMENT, 1)
            glPixelStorei(GL_PACK_ROW_LENGTH, 0)
            glPixelStorei(GL_PACK_SKIP_ROWS, 0)
            glPixelStorei(GL_PACK_SKIP_PIXELS, 0)

            val previous = glGetInteger(GL_READ_BUFFER)
            try {
                glReadBuffer(GL_BACK)
                glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, buffer)
            } finally {
                glReadBuffer(previous)
            }
        }
    }

    internal object Provider : Application.Provider {

        override fun provide(): Application {
            return GlesApplication
        }
    }
}
