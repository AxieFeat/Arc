package arc.gltest

import arc.graphics.Attachment
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.nio.ByteBuffer

/** Verify that automatic multisample resolve is a full-target operation, not a cropped host draw. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class AttachmentResolveTest {

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun resolveIgnoresHostScissor(depth: Boolean) = withPbuffer {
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

    @Test
    fun restoresDisabledColorRead() = withPbuffer {
        val size = 4
        assumeTrue(NativeGl.glGetInteger(NativeGl.GL_MAX_SAMPLES) >= 2)
        val probe = NativeGl.glGenFramebuffers()
        val target = AttachmentStore(Attachment(size, size, depthStencil = true, samples = 2))
        try {
            target.resizeStorage(size, size, size)
            clearTarget(target, 0f, 1f)
            NativeGl.glBindFramebuffer(NativeGl.GL_FRAMEBUFFER, 0)
            val color = target.attachment(0)
            clearTarget(target, 1f, 0f)
            val source = NativeGl.glGetInteger(NativeGl.GL_READ_FRAMEBUFFER_BINDING)
            // A depth-only host operation is allowed to suppress color reads on the exposed draw FBO.
            NativeGl.glReadBuffer(NativeGl.GL_NONE)
            NativeGl.glBindFramebuffer(NativeGl.GL_FRAMEBUFFER, probe)
            NativeGl.glFramebufferTexture2D(NativeGl.GL_FRAMEBUFFER, NativeGl.GL_COLOR_ATTACHMENT0, NativeGl.GL_TEXTURE_2D, color, 0)
            assertEquals(NativeGl.GL_FRAMEBUFFER_COMPLETE, NativeGl.glCheckFramebufferStatus(NativeGl.GL_FRAMEBUFFER))
            assertEquals(color, target.attachment(0))
            assertEquals(probe, NativeGl.glGetInteger(NativeGl.GL_READ_FRAMEBUFFER_BINDING))
            assertEquals(probe, NativeGl.glGetInteger(NativeGl.GL_DRAW_FRAMEBUFFER_BINDING))
            val pixel = ByteBuffer.allocateDirect(4)
            NativeGl.glReadPixels(0, 0, 1, 1, NativeGl.GL_RGBA, NativeGl.GL_UNSIGNED_BYTE, pixel)
            assertArrayEquals(byteArrayOf(-1, 0, 0, -1), ByteArray(4).also { pixel.get(it) })
            NativeGl.glBindFramebuffer(NativeGl.GL_READ_FRAMEBUFFER, source)
            assertEquals(NativeGl.GL_NONE, NativeGl.glGetInteger(NativeGl.GL_READ_BUFFER))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glBindFramebuffer(NativeGl.GL_FRAMEBUFFER, 0)
            target.destroyStorage()
            NativeGl.glDeleteFramebuffers(probe)
        }
    }

    @Test
    fun resolvesPackedDepthAndStencil() = withPbuffer {
        val size = 4
        assumeTrue(NativeGl.glGetInteger(NativeGl.GL_MAX_SAMPLES) >= 2)
        val probe = NativeGl.glGenFramebuffers()
        val array = NativeGl.glGenVertexArrays()
        val target = AttachmentStore(Attachment(size, size, depthStencil = true, samples = 2))
        val shader = NativeShader(
            shaderProfile + """
                void main() {
                    vec2 uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                    gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
                }
            """.trimIndent(),
            shaderProfile + "out vec4 color; void main() { color = vec4(0.0, 1.0, 0.0, 1.0); }",
            testShaderSettings,
        )
        try {
            target.resizeStorage(size, size, size)
            clearTarget(target, 0f, 1f)
            NativeGl.glClearBufferfi(NativeGl.GL_DEPTH_STENCIL, 0, 1f, 0)
            NativeGl.glBindFramebuffer(NativeGl.GL_FRAMEBUFFER, probe)
            val texture = NativeGl.GL_TEXTURE_2D
            NativeGl.glFramebufferTexture2D(NativeGl.GL_FRAMEBUFFER, NativeGl.GL_COLOR_ATTACHMENT0, texture, target.attachment(0), 0)
            NativeGl.glFramebufferTexture2D(NativeGl.GL_FRAMEBUFFER, NativeGl.GL_DEPTH_STENCIL_ATTACHMENT, texture, target.attachment(-1), 0)
            assertEquals(NativeGl.GL_FRAMEBUFFER_COMPLETE, NativeGl.glCheckFramebufferStatus(NativeGl.GL_FRAMEBUFFER))
            shader.compileShaders()
            shader.bind()
            NativeGl.glBindVertexArray(array)
            NativeGl.glViewport(0, 0, size, size)
            NativeGl.glEnable(NativeGl.GL_DEPTH_TEST)
            NativeGl.glDepthFunc(NativeGl.GL_EQUAL)
            NativeGl.glEnable(NativeGl.GL_STENCIL_TEST)
            val stencilMask = 0xff
            NativeGl.glStencilFunc(NativeGl.GL_EQUAL, 3, stencilMask)
            // The test triangle writes green only when both the depth and stencil comparisons pass.
            NativeGl.glDrawArrays(NativeGl.GL_TRIANGLES, 0, 3)
            assertPixel(byteArrayOf(0, 0, -1, -1))

            clearTarget(target, 1f, 0f)
            NativeGl.glClearBufferfi(NativeGl.GL_DEPTH_STENCIL, 0, 0.5f, 3)
            NativeGl.glReadBuffer(NativeGl.GL_NONE)
            NativeGl.glBindFramebuffer(NativeGl.GL_FRAMEBUFFER, probe)
            target.attachment(-1)
            assertPixel(byteArrayOf(-1, 0, 0, -1))
            NativeGl.glDrawArrays(NativeGl.GL_TRIANGLES, 0, 3)
            assertPixel(byteArrayOf(0, -1, 0, -1))
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glBindFramebuffer(NativeGl.GL_FRAMEBUFFER, 0)
            shader.cleanup()
            target.destroyStorage()
            NativeGl.glDeleteFramebuffers(probe)
            NativeGl.glDeleteVertexArrays(array)
        }
    }

    private fun assertPixel(expected: ByteArray) {
        val pixel = ByteBuffer.allocateDirect(4)
        NativeGl.glReadPixels(0, 0, 1, 1, NativeGl.GL_RGBA, NativeGl.GL_UNSIGNED_BYTE, pixel)
        assertArrayEquals(expected, ByteArray(4).also { pixel.get(it) })
    }

    private fun clearTarget(target: AttachmentStore, red: Float, blue: Float) {
        NativeGl.glBindFramebuffer(NativeGl.GL_FRAMEBUFFER, target.framebuffer())
        NativeGl.glClearColor(red, 0f, blue, 1f)
        NativeGl.glClear(NativeGl.GL_COLOR_BUFFER_BIT)
    }
}
