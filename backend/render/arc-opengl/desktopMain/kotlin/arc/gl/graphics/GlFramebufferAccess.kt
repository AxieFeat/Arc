package arc.gl.graphics

import arc.graphics.FramebufferAccess
import arc.graphics.LinearReadback
import arc.graphics.PixelFormat
import arc.graphics.RenderTarget
import org.lwjgl.opengl.GL11C.GL_DEPTH_COMPONENT
import org.lwjgl.opengl.GL11C.GL_FLOAT
import org.lwjgl.opengl.GL11C.GL_LINEAR
import org.lwjgl.opengl.GL11C.GL_RENDERER
import org.lwjgl.opengl.GL11C.GL_RGBA
import org.lwjgl.opengl.GL11C.GL_UNSIGNED_BYTE
import org.lwjgl.opengl.GL11C.GL_VENDOR
import org.lwjgl.opengl.GL11C.glGetString
import org.lwjgl.opengl.GL11C.glIsEnabled
import org.lwjgl.opengl.GL30C.GL_COLOR_ATTACHMENT0
import org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER_ATTACHMENT_ALPHA_SIZE
import org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER_ATTACHMENT_BLUE_SIZE
import org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER_ATTACHMENT_COLOR_ENCODING
import org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER_ATTACHMENT_COMPONENT_TYPE
import org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER_ATTACHMENT_GREEN_SIZE
import org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER_ATTACHMENT_RED_SIZE
import org.lwjgl.opengl.GL30C.GL_FRAMEBUFFER_SRGB
import org.lwjgl.opengl.GL30C.GL_READ_FRAMEBUFFER
import org.lwjgl.opengl.GL30C.GL_UNSIGNED_NORMALIZED
import org.lwjgl.opengl.GL30C.glGetFramebufferAttachmentParameteri
import org.lwjgl.system.MemoryUtil.memAlloc
import org.lwjgl.system.MemoryUtil.memFree
import java.nio.ByteBuffer

internal class GlFramebufferAccess : GlContextResource(), FramebufferAccess {

    override val renderer: String
        get() = description(GL_RENDERER)

    override val vendor: String
        get() = description(GL_VENDOR)

    override fun colorFormat(target: RenderTarget): PixelFormat {
        requireSource(target)
        check(component(GL_FRAMEBUFFER_ATTACHMENT_COLOR_ENCODING) == GL_LINEAR) { "Expected linear color storage" }

        val type = component(GL_FRAMEBUFFER_ATTACHMENT_COMPONENT_TYPE)
        val bits = component(GL_FRAMEBUFFER_ATTACHMENT_RED_SIZE)
        check(component(GL_FRAMEBUFFER_ATTACHMENT_GREEN_SIZE) == bits &&
                component(GL_FRAMEBUFFER_ATTACHMENT_BLUE_SIZE) == bits &&
                component(GL_FRAMEBUFFER_ATTACHMENT_ALPHA_SIZE) == bits) { "Unequal channel widths" }

        return when {
            type == GL_UNSIGNED_NORMALIZED && bits == Byte.SIZE_BITS -> PixelFormat.RGBA8
            type == GL_FLOAT && bits == Short.SIZE_BITS -> PixelFormat.RGBA16F
            else -> error("Unsupported color attachment")
        }
    }

    override fun readRgba8(target: RenderTarget): ByteArray {
        require(colorFormat(target) == PixelFormat.RGBA8) { "Expected normalized RGBA8" }

        return capture(target, GL_RGBA, GL_UNSIGNED_BYTE) { buffer, stride, _ ->
            val pixels = ByteArray(buffer.capacity())
            for (row in 0 until target.height) {
                buffer.get(row * stride, pixels, (target.height - row - 1) * stride, stride)
            }

            pixels
        }
    }

    override fun readDepth(target: RenderTarget): FloatArray {
        requireSource(target)
        require(target.depthStencil) { "Depth storage required" }

        return capture(target, GL_DEPTH_COMPONENT, GL_FLOAT) { buffer, stride, _ ->
            floats(buffer, stride, target.height)
        }
    }

    override fun readLinearRgba(target: RenderTarget): FloatArray = readLinearRgbaWithEvidence(target).samples

    override fun readLinearRgbaWithEvidence(target: RenderTarget): LinearReadback {
        require(colorFormat(target) == PixelFormat.RGBA16F) { "Expected linear RGBA16F" }

        return capture(target, GL_RGBA, GL_FLOAT) { buffer, stride, pack ->
            pack.evidence(floats(buffer, stride, target.height))
        }
    }

    override fun <T> withSrgbWrites(enabled: Boolean, block: () -> T): T {
        requireCurrentContext()
        val previous = glIsEnabled(GL_FRAMEBUFFER_SRGB)

        try {
            if (previous != enabled) glToggle(GL_FRAMEBUFFER_SRGB, enabled)
            return block()
        } finally {
            // Never mutate a replacement context during unwinding.
            requireCurrentContext()
            if (glIsEnabled(GL_FRAMEBUFFER_SRGB) != previous) glToggle(GL_FRAMEBUFFER_SRGB, previous)
        }
    }

    private fun description(field: Int): String {
        requireCurrentContext()
        return checkNotNull(glGetString(field)) { "Missing device description" }
    }

    private fun requireSource(target: RenderTarget) {
        requireCurrentContext()
        require(target is GlRenderTarget) { "Foreign target" }
        target.requireReadable()
    }

    private fun component(field: Int): Int =
        glGetFramebufferAttachmentParameteri(GL_READ_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, field)

    private fun floats(buffer: ByteBuffer, stride: Int, height: Int): FloatArray {
        val source = buffer.asFloatBuffer()
        val pixels = FloatArray(source.capacity())
        for (row in 0 until height) {
            source.get(row * stride, pixels, (height - row - 1) * stride, stride)
        }

        return pixels
    }

    private inline fun <T> capture(
        target: RenderTarget,
        format: Int,
        type: Int,
        copy: (ByteBuffer, Int, GlPixelPack) -> T,
    ): T {
        val channels = if (format == GL_RGBA) COLOR_CHANNELS else 1
        val bytes = if (type == GL_FLOAT) Float.SIZE_BYTES else Byte.SIZE_BYTES
        val stride = Math.multiplyExact(target.width, channels)
        val size = Math.multiplyExact(Math.multiplyExact(stride, target.height), bytes)

        // Never expose uninitialized native memory after a failed transfer.
        val storage = memAlloc(size)
        try {
            val pack = GlPixelPack()
            pack.use { it.transfer(target.width, target.height, format, type, storage) }

            return copy(storage, stride, pack)
        } finally {
            memFree(storage)
        }
    }

    private companion object {

        const val COLOR_CHANNELS = 4
    }
}
