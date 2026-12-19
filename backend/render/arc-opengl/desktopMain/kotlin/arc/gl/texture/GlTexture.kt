package arc.gl.texture

import arc.gl.graphics.GlContextResource
import org.lwjgl.opengl.GL11.glDeleteTextures
import org.lwjgl.opengl.GL11.glGenTextures

internal open class GlTexture : GlContextResource(), GlTextureBinding {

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
