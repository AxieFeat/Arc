package arc.samples

import arc.graphics.RenderContext
import arc.graphics.TextureSampler
import arc.graphics.vertex.VertexBuffer
import arc.shader.ShaderInstance
import arc.texture.Texture

internal class ControlScene(
    private val context: RenderContext,
    private val shader: ShaderInstance,
    private val texture: Texture,
    private val sampler: TextureSampler,
    val vertices: VertexBuffer
) {

    fun draw() {
        context.beginScopedPass(TEXTURE_UNITS).use {
            shader.bind()
            shader.setUniform("image", 0)
            context.bindTexture(texture)
            context.bindSampler(sampler)

            context.drawer.draw(vertices)
            shader.unbind()
        }
    }

    companion object {

        private val TEXTURE_UNITS = setOf(0)
    }
}
