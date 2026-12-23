package arc.gl.graphics

import arc.gl.texture.GlTextureBinding
import arc.gl.texture.TextureUtil
import org.lwjgl.opengl.GL33C as GL

internal class GlRgbaTexture(width: Int, height: Int, rgba: ByteArray) : GlContextResource(), GlTextureBinding {

    private var id = 0

    init {
        id = GL.glGenTextures()
        check(id != 0) { "Could not create texture" }
        try {
            TextureUtil.uploadRgba(id, width, height, rgba)
        } catch (failure: Throwable) {
            cleanup()
            throw failure
        }
    }

    override fun checkedId(): Int {
        requireCurrentContext()
        check(id != 0) { "RGBA texture is closed" }
        return id
    }

    override fun cleanup() {
        if (id != 0) {
            if (isCurrentContext()) GL.glDeleteTextures(id)
            id = 0
        }
    }
}
