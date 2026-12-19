package arc.gles.texture

import arc.gles.graphics.GlesRenderContext
import arc.texture.Texture

internal interface GlesTextureBinding : Texture {

    fun checkedId(): Int

    override fun bind() {
        GlesRenderContext.bindTexture(this, 0)
    }

    override fun unbind() {
        GlesRenderContext.bindTexture(null, 0)
    }
}
