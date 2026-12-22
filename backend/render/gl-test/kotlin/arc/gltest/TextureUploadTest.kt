package arc.gltest

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.nio.ByteBuffer

/** Regression for uploading an atlas while embedded in a host's pixel-transfer pass. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class TextureUploadTest {

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun uploadRestoresHostUnpack(atlas: Boolean) = withPbuffer {
        val width = 3
        val height = 2
        val rgba = ByteArray(width * height * 4) { it.toByte() }
        val pixels = ByteBuffer.allocateDirect(rgba.size + 1).put(0).put(rgba).flip().position(1)
        val texture = NativeGl.glGenTextures()
        val previousTexture = NativeGl.glGenTextures()
        val previousBuffer = NativeGl.glGenBuffers()
        val framebuffer = NativeGl.glGenFramebuffers()
        try {
            NativeGl.glActiveTexture(NativeGl.GL_TEXTURE1)
            NativeGl.glBindTexture(NativeGl.GL_TEXTURE_2D, previousTexture)
            NativeGl.glBindBuffer(NativeGl.GL_PIXEL_UNPACK_BUFFER, previousBuffer)
            val unpackBytes = 128L
            NativeGl.glBufferData(NativeGl.GL_PIXEL_UNPACK_BUFFER, unpackBytes, NativeGl.GL_STREAM_DRAW)
            NativeGl.glPixelStorei(NativeGl.GL_UNPACK_ALIGNMENT, 8)
            NativeGl.glPixelStorei(NativeGl.GL_UNPACK_ROW_LENGTH, width + 2)
            NativeGl.glPixelStorei(NativeGl.GL_UNPACK_SKIP_ROWS, 1)
            NativeGl.glPixelStorei(NativeGl.GL_UNPACK_SKIP_PIXELS, 1)

            if (atlas) {
                TextureUpload.uploadAtlas(texture, width, height, pixels)
            } else {
                TextureUpload.uploadRgba(texture, width, height, rgba)
            }

            assertEquals(1, pixels.position())
            assertEquals(NativeGl.GL_TEXTURE1, NativeGl.glGetInteger(NativeGl.GL_ACTIVE_TEXTURE))
            assertEquals(previousTexture, NativeGl.glGetInteger(NativeGl.GL_TEXTURE_BINDING_2D))
            assertEquals(previousBuffer, NativeGl.glGetInteger(NativeGl.GL_PIXEL_UNPACK_BUFFER_BINDING))
            assertEquals(8, NativeGl.glGetInteger(NativeGl.GL_UNPACK_ALIGNMENT))
            assertEquals(width + 2, NativeGl.glGetInteger(NativeGl.GL_UNPACK_ROW_LENGTH))
            assertEquals(1, NativeGl.glGetInteger(NativeGl.GL_UNPACK_SKIP_ROWS))
            assertEquals(1, NativeGl.glGetInteger(NativeGl.GL_UNPACK_SKIP_PIXELS))

            NativeGl.glBindFramebuffer(NativeGl.GL_READ_FRAMEBUFFER, framebuffer)
            NativeGl.glFramebufferTexture2D(NativeGl.GL_READ_FRAMEBUFFER, NativeGl.GL_COLOR_ATTACHMENT0, NativeGl.GL_TEXTURE_2D, texture, 0)
            assertEquals(NativeGl.GL_FRAMEBUFFER_COMPLETE, NativeGl.glCheckFramebufferStatus(NativeGl.GL_READ_FRAMEBUFFER))
            val result = ByteBuffer.allocateDirect(rgba.size)
            NativeGl.glReadPixels(0, 0, width, height, NativeGl.GL_RGBA, NativeGl.GL_UNSIGNED_BYTE, result)
            assertArrayEquals(rgba, ByteArray(rgba.size).also { result.get(it) })
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        } finally {
            NativeGl.glDeleteFramebuffers(framebuffer)
            NativeGl.glDeleteTextures(texture)
            NativeGl.glDeleteTextures(previousTexture)
            NativeGl.glDeleteBuffers(previousBuffer)
        }
    }
}
