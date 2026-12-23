package arc.gl.texture

import arc.texture.NativeTextureLoader
import arc.texture.TextureAtlas

internal class GlTextureAtlas(
    override val width: Int,
    override val height: Int
) : GlTexture(), TextureAtlas {

    companion object {

        val factory = NativeTextureLoader.Factory { width, height, pixels ->
            val texture = GlTextureAtlas(width, height)
            try {
                TextureUtil.uploadAtlas(texture.id, width, height, pixels)
                texture
            } catch (failure: Throwable) {
                texture.cleanup()
                throw failure
            }
        }
    }
}
