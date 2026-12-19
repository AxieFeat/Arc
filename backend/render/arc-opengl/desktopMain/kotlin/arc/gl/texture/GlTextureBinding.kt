package arc.gl.texture

import arc.gl.graphics.GlRenderContext
import arc.texture.Texture

internal interface GlTextureBinding : Texture {

    fun checkedId(): Int

    override fun bind() {
        GlRenderContext.bindTexture(this, 0)
    }

    override fun unbind() {
        GlRenderContext.bindTexture(null, 0)
    }
}
