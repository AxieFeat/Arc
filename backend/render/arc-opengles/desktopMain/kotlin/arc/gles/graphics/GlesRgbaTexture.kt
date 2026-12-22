package arc.gles.graphics

import arc.gles.texture.GlesTextureBinding
import arc.gles.texture.TextureUtil
import org.lwjgl.opengles.GLES30 as GL

internal class GlesRgbaTexture(width: Int, height: Int, rgba: ByteArray) : GlesContextResource(), GlesTextureBinding {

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
