package arc.gles.texture

import arc.gles.graphics.GlesContextResource
import arc.gles.graphics.GlesRenderContext
import arc.texture.Texture
import org.lwjgl.opengles.GLES20.glDeleteTextures
import org.lwjgl.opengles.GLES20.glGenTextures

internal interface GlesTextureBinding : Texture {

    fun checkedId(): Int

    override fun bind() {
        GlesRenderContext.bindTexture(this, 0)
    }

    override fun unbind() {
        GlesRenderContext.bindTexture(null, 0)
    }
}

internal open class GlesTexture : GlesContextResource(), GlesTextureBinding {

    var id: Int = glGenTextures()
        private set

    override fun checkedId(): Int {
        requireCurrentContext()
        check(id != 0) { "Texture is closed" }
        return id
    }

    override fun cleanup() {
        if (id != 0) {
            if (isCurrentContext()) glDeleteTextures(id)
            id = 0
        }
    }
}
