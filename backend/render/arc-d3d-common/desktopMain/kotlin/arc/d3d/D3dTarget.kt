package arc.d3d

import arc.graphics.Attachment
import arc.graphics.RenderTarget

internal class D3dTarget(val context: D3dContext, description: Attachment) : RenderTarget {

    override val resourceGeneration = context.resourceGeneration
    override val depthStencil = description.depthStencil
    override val width get() = colorTexture.width
    override val height get() = colorTexture.height

    override var colorTexture = D3dTexture(context, description.width, description.height, null, depthStencil)
        private set

    override fun resize(width: Int, height: Int): Boolean {
        context.checkFree(this)
        check(colorTexture.id != 0)
        if (this.width == width && this.height == height) return false

        val replacement = D3dTexture(context, width, height, null, depthStencil)
        colorTexture.dispose()
        colorTexture = replacement
        return true
    }

    override fun cleanup() {
        if (colorTexture.id == 0) return
        context.checkFree(this)
        colorTexture.dispose()
    }
}
