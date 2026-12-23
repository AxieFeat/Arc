package arc.gles.texture

import arc.graphics.RgbaImage
import org.lwjgl.opengles.GLES30 as GL
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer

internal object TextureUtil {

    fun uploadRgba(id: Int, width: Int, height: Int, rgba: ByteArray) {
        validateSize(width, height, rgba.size)
        val pixels = MemoryUtil.memAlloc(rgba.size)
        try {
            pixels.put(rgba).flip()
            upload(id, width, height, pixels, atlas = false)
        } finally {
            MemoryUtil.memFree(pixels)
        }
    }

    fun uploadAtlas(id: Int, width: Int, height: Int, pixels: ByteBuffer) {
        require(pixels.isDirect) { "Texture atlas requires direct RGBA pixels" }
        validateSize(width, height, pixels.remaining())
        upload(id, width, height, pixels, atlas = true)
    }

    private fun validateSize(width: Int, height: Int, bytes: Int) {
        require(bytes == RgbaImage.byteCount(width, height)) { "RGBA texture requires exactly width * height * 4 bytes" }
        val maximum = GL.glGetInteger(GL.GL_MAX_TEXTURE_SIZE)
        require(width <= maximum && height <= maximum) { "RGBA texture exceeds the context texture-size limit" }
    }

    /**
     * Upload tightly packed RGBA8 from client memory on the current texture unit.
     * Raw GL callers may have left an unpack buffer, row stride or subimage offset active.
     */
    private fun upload(id: Int, width: Int, height: Int, pixels: ByteBuffer, atlas: Boolean) {
        val texture = GL.glGetInteger(GL.GL_TEXTURE_BINDING_2D)
        val buffer = GL.glGetInteger(GL.GL_PIXEL_UNPACK_BUFFER_BINDING)
        val alignment = GL.glGetInteger(GL.GL_UNPACK_ALIGNMENT)
        val rowLength = GL.glGetInteger(GL.GL_UNPACK_ROW_LENGTH)
        val skipRows = GL.glGetInteger(GL.GL_UNPACK_SKIP_ROWS)
        val skipPixels = GL.glGetInteger(GL.GL_UNPACK_SKIP_PIXELS)
        try {
            GL.glBindTexture(GL.GL_TEXTURE_2D, id)
            if (buffer != 0) GL.glBindBuffer(GL.GL_PIXEL_UNPACK_BUFFER, 0)
            if (alignment != 4) GL.glPixelStorei(GL.GL_UNPACK_ALIGNMENT, 4)
            if (rowLength != 0) GL.glPixelStorei(GL.GL_UNPACK_ROW_LENGTH, 0)
            if (skipRows != 0) GL.glPixelStorei(GL.GL_UNPACK_SKIP_ROWS, 0)
            if (skipPixels != 0) GL.glPixelStorei(GL.GL_UNPACK_SKIP_PIXELS, 0)
            GL.glTexImage2D(GL.GL_TEXTURE_2D, 0, GL.GL_RGBA8, width, height, 0, GL.GL_RGBA, GL.GL_UNSIGNED_BYTE, pixels)
            GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MIN_FILTER, GL.GL_LINEAR)
            GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_MAG_FILTER, GL.GL_LINEAR)
            if (atlas) {
                // Keep the legacy atlas' repeat wrapping and generated mip levels.
                GL.glGenerateMipmap(GL.GL_TEXTURE_2D)
            } else {
                GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_WRAP_S, GL.GL_CLAMP_TO_EDGE)
                GL.glTexParameteri(GL.GL_TEXTURE_2D, GL.GL_TEXTURE_WRAP_T, GL.GL_CLAMP_TO_EDGE)
            }
        } finally {
            if (skipPixels != 0) GL.glPixelStorei(GL.GL_UNPACK_SKIP_PIXELS, skipPixels)
            if (skipRows != 0) GL.glPixelStorei(GL.GL_UNPACK_SKIP_ROWS, skipRows)
            if (rowLength != 0) GL.glPixelStorei(GL.GL_UNPACK_ROW_LENGTH, rowLength)
            if (alignment != 4) GL.glPixelStorei(GL.GL_UNPACK_ALIGNMENT, alignment)
            if (buffer != 0) GL.glBindBuffer(GL.GL_PIXEL_UNPACK_BUFFER, buffer)
            GL.glBindTexture(GL.GL_TEXTURE_2D, texture)
        }
    }
}
