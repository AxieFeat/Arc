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

    // A native fence-retirement allocation may fail both while replacing and while rolling back.
    // Keep ownership of any unpublished replacement until the render thread can retry.
    private var rollback: D3dTexture? = null

    private fun discardRollback() {
        rollback?.dispose()
        rollback = null
    }

    private inline fun Throwable.attempt(action: () -> Unit) {
        runCatching(action).onFailure { if (it !== this) addSuppressed(it) }
    }

    override fun resize(width: Int, height: Int): Boolean {
        context.checkFree(this)
        check(colorTexture.id != 0)
        discardRollback()
        if (this.width == width && this.height == height) return false

        val replacement = D3dTexture(context, width, height, null, depthStencil)
        try {
            colorTexture.dispose()
        } catch (failure: Throwable) {
            rollback = replacement
            failure.attempt { discardRollback() }
            throw failure
        }
        colorTexture = replacement
        return true
    }

    override fun cleanup() {
        if (colorTexture.id == 0 && rollback == null) return
        context.checkFree(this)
        try {
            discardRollback()
        } catch (failure: Throwable) {
            failure.attempt { colorTexture.dispose() }
            throw failure
        }
        colorTexture.dispose()
    }
}
