package arc.samples

import arc.graphics.RenderContext
import arc.shader.ShaderInstance
import arc.texture.Texture

internal open class TestRenderContext(override var resourceGeneration: Long = 1L) : RenderContext {

    override var surfaceGeneration = 1L
    override val shader get() = error("Unexpected shader access")
    override val texture get() = error("Unexpected texture access")
    override val drawer get() = error("Unexpected drawer access")

    override fun bindShader(shader: ShaderInstance) = Unit
    override fun bindTexture(texture: Texture) = Unit
    override fun beginFrame() = Unit
    override fun endFrame() = Unit
    override fun enableDepthTest() = Unit
    override fun disableDepthTest() = Unit
    override fun enableCull() = Unit
    override fun disableCull() = Unit
    override fun enableBlend() = Unit
    override fun disableBlend() = Unit
    override fun colorMask(red: Boolean, green: Boolean, blue: Boolean, alpha: Boolean) = Unit
    override fun depthMask(value: Boolean) = Unit
    override fun setViewport(x: Int, y: Int, width: Int, height: Int) = Unit
    override fun resetViewport() = Unit
    override fun clearColor(red: Float, green: Float, blue: Float, alpha: Float) = Unit
    override fun clear(color: Boolean, depth: Boolean, stencil: Boolean) = Unit
}
