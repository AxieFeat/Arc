package arc.gltest

import arc.graphics.Attachment
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.nio.ByteBuffer

/** Verify that automatic multisample resolve is a full-target operation, not a cropped host draw. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class AttachmentResolveTest {

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun resolvesOutsideHostScissorAndPreservesBindings(depth: Boolean) = withPbuffer {
        val size = 8
        val samples = 4
        assumeTrue(NativeGl.glGetInteger(NativeGl.GL_MAX_SAMPLES) >= samples) { "Four-sample storage is unavailable" }
        val hostDraw = NativeGl.glGenFramebuffers()
        val hostRead = NativeGl.glGenFramebuffers()
        val hostTexture = NativeGl.glGenTextures()
        val hostUnpack = NativeGl.glGenBuffers()
        val hostRenderbuffer = NativeGl.glGenRenderbuffers()
        val target = AttachmentStore(Attachment(size, size, depthStencil = depth, samples = samples))
        try {
            NativeGl.glBindFramebuffer(NativeGl.GL_DRAW_FRAMEBUFFER, hostDraw)
            NativeGl.glBindFramebuffer(NativeGl.GL_READ_FRAMEBUFFER, hostRead)
            NativeGl.glBindRenderbuffer(NativeGl.GL_RENDERBUFFER, hostRenderbuffer)
            NativeGl.glActiveTexture(NativeGl.GL_TEXTURE1)
            NativeGl.glBindTexture(NativeGl.GL_TEXTURE_2D, hostTexture)
            // Bound, empty PBO: TexImage2D(..., 0L) must not read offset zero from it.
            NativeGl.glBindBuffer(NativeGl.GL_PIXEL_UNPACK_BUFFER, hostUnpack)
            target.resizeStorage(size, size, size)

            assertEquals(hostDraw, NativeGl.glGetInteger(NativeGl.GL_DRAW_FRAMEBUFFER_BINDING))
            assertEquals(hostRead, NativeGl.glGetInteger(NativeGl.GL_READ_FRAMEBUFFER_BINDING))
            assertEquals(hostTexture, NativeGl.glGetInteger(NativeGl.GL_TEXTURE_BINDING_2D))
            assertEquals(NativeGl.GL_TEXTURE1, NativeGl.glGetInteger(NativeGl.GL_ACTIVE_TEXTURE))
            assertEquals(hostUnpack, NativeGl.glGetInteger(NativeGl.GL_PIXEL_UNPACK_BUFFER_BINDING))
            assertEquals(hostRenderbuffer, NativeGl.glGetInteger(NativeGl.GL_RENDERBUFFER_BINDING))

            // Seed *resolved* storage with blue first; a later clipped blit must not leave it blue.
            clearTarget(target, 0f, 1f)
            NativeGl.glBindFramebuffer(NativeGl.GL_FRAMEBUFFER, 0)
            target.attachment(0)
            clearTarget(target, 1f, 0f)
            NativeGl.glBindFramebuffer(NativeGl.GL_DRAW_FRAMEBUFFER, hostDraw)
            NativeGl.glBindFramebuffer(NativeGl.GL_READ_FRAMEBUFFER, hostRead)
            NativeGl.glScissor(0, 0, 1, 1)
            NativeGl.glEnable(NativeGl.GL_SCISSOR_TEST)

            val color = target.attachment(0)

            assertTrue(NativeGl.glIsEnabled(NativeGl.GL_SCISSOR_TEST))
            val clip = IntArray(4)
            NativeGl.glGetIntegerv(NativeGl.GL_SCISSOR_BOX, clip)
            assertArrayEquals(intArrayOf(0, 0, 1, 1), clip)
            assertEquals(hostDraw, NativeGl.glGetInteger(NativeGl.GL_DRAW_FRAMEBUFFER_BINDING))
            assertEquals(hostRead, NativeGl.glGetInteger(NativeGl.GL_READ_FRAMEBUFFER_BINDING))
            NativeGl.glFramebufferTexture2D(NativeGl.GL_READ_FRAMEBUFFER, NativeGl.GL_COLOR_ATTACHMENT0, NativeGl.GL_TEXTURE_2D, color, 0)
            assertEquals(NativeGl.GL_FRAMEBUFFER_COMPLETE, NativeGl.glCheckFramebufferStatus(NativeGl.GL_READ_FRAMEBUFFER))
            val remotePixel = ByteBuffer.allocateDirect(4)
            NativeGl.glReadPixels(size - 1, size - 1, 1, 1, NativeGl.GL_RGBA, NativeGl.GL_UNSIGNED_BYTE, remotePixel)
            assertArrayEquals(byteArrayOf(-1, 0, 0, -1), ByteArray(4).also { remotePixel.get(it) })
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            target.destroyStorage()
            NativeGl.glDeleteFramebuffers(hostRead)
            NativeGl.glDeleteFramebuffers(hostDraw)
            NativeGl.glDeleteRenderbuffers(hostRenderbuffer)
            NativeGl.glDeleteTextures(hostTexture)
            NativeGl.glDeleteBuffers(hostUnpack)
        }
    }

    private fun clearTarget(target: AttachmentStore, red: Float, blue: Float) {
        NativeGl.glBindFramebuffer(NativeGl.GL_FRAMEBUFFER, target.framebuffer())
        NativeGl.glClearColor(red, 0f, blue, 1f)
        NativeGl.glClear(NativeGl.GL_COLOR_BUFFER_BIT)
    }
}
