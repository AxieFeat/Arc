package arc.gles.texture

import arc.texture.NativeTextureLoader
import arc.texture.TextureAtlas

internal class GlesTextureAtlas(
    override val width: Int,
    override val height: Int
) : GlesTexture(), TextureAtlas {

    companion object {

        val factory = NativeTextureLoader.Factory { width, height, pixels ->
            val texture = GlesTextureAtlas(width, height)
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
