package arc.gltest

import arc.gl.graphics.GlPixelPack
import arc.graphics.Attachment
import arc.graphics.FramebufferAccess
import arc.graphics.LinearReadback
import arc.graphics.LinearReadback.Clamp
import arc.graphics.PixelFormat
import arc.graphics.PixelRect
import arc.graphics.RenderContext
import arc.graphics.RenderTarget
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.opengl.GL11C.GL_DEPTH_BUFFER_BIT
import org.lwjgl.opengl.GL11C.GL_FALSE
import org.lwjgl.opengl.GL11C.GL_FLOAT
import org.lwjgl.opengl.GL11C.GL_INT
import org.lwjgl.opengl.GL11C.GL_NONE
import org.lwjgl.opengl.GL11C.GL_PACK_SKIP_ROWS
import org.lwjgl.opengl.GL11C.GL_READ_BUFFER
import org.lwjgl.opengl.GL11C.GL_RGBA
import org.lwjgl.opengl.GL11C.GL_TRUE
import org.lwjgl.opengl.GL11C.glClear
import org.lwjgl.opengl.GL11C.glClearDepth
import org.lwjgl.opengl.GL11C.glGetInteger
import org.lwjgl.opengl.GL11C.glIsEnabled
import org.lwjgl.opengl.GL11C.glReadBuffer
import org.lwjgl.opengl.GL11C.glReadPixels
import org.lwjgl.opengl.GL15C.glBindBuffer
import org.lwjgl.opengl.GL15C.glDeleteBuffers
import org.lwjgl.opengl.GL15C.glGenBuffers
import org.lwjgl.opengl.GL21C.GL_PIXEL_PACK_BUFFER
import org.lwjgl.opengl.GL21C.GL_PIXEL_PACK_BUFFER_BINDING
import org.lwjgl.opengl.GL30C.GL_CLAMP_READ_COLOR
import org.lwjgl.opengl.GL30C.GL_FIXED_ONLY
import org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER_SRGB
import org.lwjgl.opengl.GL30C.GL_RGBA_INTEGER
import org.lwjgl.opengl.GL30C.glClampColor
import org.lwjgl.system.MemoryStack

internal object FramebufferChecks {

    private const val CHANNELS = 4
    private val logger = KotlinLogging.logger {}

    fun verify(context: RenderContext) {
        val access = checkNotNull(context.framebuffer)
        check(access.vendor.isNotBlank() && access.renderer.isNotBlank())
        verifyEncoding(access)

        context.createRenderTarget(1, 2).use { target ->
            context.beginScopedPass().use {
                check(runCatching { access.readRgba8(target) }.exceptionOrNull() is IllegalStateException)
                context.bindTarget(target)
                check(runCatching { access.readDepth(target) }.exceptionOrNull() is IllegalArgumentException)
                check(runCatching { access.readLinearRgba(target) }.exceptionOrNull() is IllegalArgumentException)
                context.clearTarget(1f, 0f, 0f, 1f)
                context.setScissor(PixelRect(0, 1, 1, 1))
                context.clearTarget(0f, 1f, 0f, 1f)

                check(access.readRgba8(target).contentEquals(byteArrayOf(0, -1, 0, -1, -1, 0, 0, -1)))
            }
        }

        context.device.createRenderTarget(Attachment(1, 2, format = PixelFormat.RGBA16F)).use { target ->
            context.beginScopedPass().use {
                context.bindTarget(target)
                context.clearTarget(2f, -1f, 0f, 1f, depth = true)
                context.setScissor(PixelRect(0, 1, 1, 1))
                context.clearTarget(3f, 0f, 1f, 1f)
                glClearDepth(0.0)
                glClear(GL_DEPTH_BUFFER_BIT)

                verifyTransfer(access, target)
            }
        }
    }

    private fun verifyEncoding(access: FramebufferAccess) {
        val original = glIsEnabled(GL_FRAMEBUFFER_SRGB)
        val expected = IllegalStateException("Draw failed")
        val failure = runCatching {
            access.withSrgbWrites(!original) {
                check(glIsEnabled(GL_FRAMEBUFFER_SRGB) != original)
                access.withSrgbWrites(original) { check(glIsEnabled(GL_FRAMEBUFFER_SRGB) == original) }
                check(glIsEnabled(GL_FRAMEBUFFER_SRGB) != original)
                throw expected
            }
        }

        check(failure.exceptionOrNull() === expected)
        check(glIsEnabled(GL_FRAMEBUFFER_SRGB) == original)
    }

    private fun verifyTransfer(access: FramebufferAccess, target: RenderTarget) {
        val previous = glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING)
        val clamp = glGetInteger(GL_CLAMP_READ_COLOR)
        val selection = glGetInteger(GL_READ_BUFFER)
        val buffer = glGenBuffers()
        val layout = ReadbackPackFixture()

        try {
            glClampColor(GL_CLAMP_READ_COLOR, GL_TRUE)
            MemoryStack.stackPush().use { stack ->
                // Establish that the same source really clips with the original policy.
                val raw = stack.mallocFloat(CHANNELS)
                glReadPixels(0, 0, 1, 1, GL_RGBA, GL_FLOAT, raw)
                check(raw[0] == 1f && raw[1] == 0f)
            }

            glReadBuffer(GL_NONE)
            glBindBuffer(GL_PIXEL_PACK_BUFFER, buffer)
            layout.install()
            verifyFailedRead(buffer)
            layout.requireInstalled()
            verifyObservations(access, target)
            layout.requireInstalled()

            check(access.colorFormat(target) == PixelFormat.RGBA16F)
            check(runCatching { access.readRgba8(target) }.exceptionOrNull() is IllegalArgumentException)
            check(access.readLinearRgba(target).contentEquals(floatArrayOf(3f, 0f, 1f, 1f, 2f, -1f, 0f, 1f)))
            check(access.readDepth(target).contentEquals(floatArrayOf(0f, 1f)))

            check(glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING) == buffer)
            check(glGetInteger(GL_PACK_SKIP_ROWS) == 1)
            check(glGetInteger(GL_CLAMP_READ_COLOR) == GL_TRUE)
            check(glGetInteger(GL_READ_BUFFER) == GL_NONE)
        } finally {
            glBindBuffer(GL_PIXEL_PACK_BUFFER, previous)
            glDeleteBuffers(buffer)
            layout.close()
            glClampColor(GL_CLAMP_READ_COLOR, clamp)
            glReadBuffer(selection)
        }
    }

    private fun verifyFailedRead(buffer: Int) {
        val pack = GlPixelPack()
        val failure = runCatching {
            MemoryStack.stackPush().use { stack ->
                // The real transfer rejects an integer format for this floating-point attachment.
                val storage = stack.malloc(CHANNELS * Int.SIZE_BYTES)
                pack.use { it.transfer(1, 1, GL_RGBA_INTEGER, GL_INT, storage) }
            }
        }

        check(failure.exceptionOrNull()?.message == GlPixelPack.TRANSFER_ERROR)
        check(runCatching { pack.evidence(FloatArray(0)) }.exceptionOrNull() is IllegalStateException)
        check(glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING) == buffer)
        check(glGetInteger(GL_PACK_SKIP_ROWS) == 1)
        check(glGetInteger(GL_CLAMP_READ_COLOR) == GL_TRUE)
        check(glGetInteger(GL_READ_BUFFER) == GL_NONE)
    }

    private fun verifyObservations(access: FramebufferAccess, target: RenderTarget) {
        val first = observe(access, target)
        check(first.clampBefore == Clamp.ENABLED && first.clampAfter == Clamp.ENABLED)
        check(first.clampDuring == Clamp.DISABLED && first.isPackRestored)
        check(first.samples.contentEquals(floatArrayOf(3f, 0f, 1f, 1f, 2f, -1f, 0f, 1f)))

        glClampColor(GL_CLAMP_READ_COLOR, GL_FIXED_ONLY)
        val fixed = observe(access, target)
        check(fixed.clampBefore == Clamp.FIXED_POINT_ONLY && fixed.clampAfter == fixed.clampBefore)
        check(fixed.clampDuring == Clamp.DISABLED && fixed.isPackRestored)
        check(glGetInteger(GL_CLAMP_READ_COLOR) == GL_FIXED_ONLY)

        glClampColor(GL_CLAMP_READ_COLOR, GL_FALSE)
        val last = observe(access, target)
        check(last.clampBefore == Clamp.DISABLED && last.clampAfter == Clamp.DISABLED)
        check(last.clampDuring == Clamp.DISABLED && last.isPackRestored)
        check(glGetInteger(GL_CLAMP_READ_COLOR) == GL_FALSE)
        check(first.clampBefore == Clamp.ENABLED && first.samples !== last.samples)
        glClampColor(GL_CLAMP_READ_COLOR, GL_TRUE)
    }

    private fun observe(access: FramebufferAccess, target: RenderTarget): LinearReadback {
        val observation = access.readLinearRgbaWithEvidence(target)
        logger.info {
            "Measured HDR ${observation.clampBefore}/${observation.clampDuring}/${observation.clampAfter}, " +
                    "pack restored=${observation.isPackRestored}, samples=${observation.samples.contentToString()}"
        }

        return observation
    }
}
