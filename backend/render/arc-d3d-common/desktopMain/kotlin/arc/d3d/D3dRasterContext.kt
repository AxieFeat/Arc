package arc.d3d

import arc.graphics.BlendState
import arc.graphics.CompareFunction
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.PixelRect

@Suppress("MagicNumber") // Each write-mask bit corresponds to a channel in the native bridge.
internal abstract class D3dRasterContext : Direct3DContext {

    abstract val bridge: D3dBridge
    abstract val state: D3dState

    abstract fun checkFrame()

    override fun clearColor(red: Float, green: Float, blue: Float, alpha: Float) {
        state.red = red
        state.green = green
        state.blue = blue
        state.alpha = alpha
    }

    override fun clear(color: Boolean, depth: Boolean, stencil: Boolean) {
        checkFrame()
        require(state.scissor == null && (!color || state.mask == 15)) { "Partial clears are unavailable" }
        val flags = (if (color) 1 else 0) or (if (depth && state.depth.writeEnabled) 2 else 0) or (if (stencil) 4 else 0)
        bridge.clear(state.target?.colorTexture?.id ?: 0, flags, state.red, state.green, state.blue, state.alpha)
    }

    override fun setDepth(state: DepthState) {
        require(state.comparison == CompareFunction.LESS)
        this.state.depth = state
    }

    override fun enableDepthTest() {
        setDepth(state.depth.copy(testEnabled = true))
    }

    override fun disableDepthTest() {
        setDepth(state.depth.copy(testEnabled = false))
    }

    override fun depthMask(value: Boolean) {
        setDepth(state.depth.copy(writeEnabled = value))
    }

    override fun setCull(mode: CullMode) {
        state.cull = mode
    }

    override fun enableCull() {
        setCull(CullMode.BACK)
    }

    override fun disableCull() {
        setCull(CullMode.NONE)
    }

    override fun setBlend(state: BlendState) {
        require(!state.enabled || state == BlendState.PREMULTIPLIED_ALPHA)
        this.state.blend = state.enabled
    }

    override fun enableBlend() {
        setBlend(BlendState.PREMULTIPLIED_ALPHA)
    }

    override fun disableBlend() {
        setBlend(BlendState.DISABLED)
    }

    override fun setScissor(rectangle: PixelRect?) {
        state.scissor = rectangle
    }

    override fun setViewport(x: Int, y: Int, width: Int, height: Int) {
        state.viewport = PixelRect(x, y, width, height)
    }

    override fun resetViewport() {
        state.viewport = null
    }

    override fun colorMask(red: Boolean, green: Boolean, blue: Boolean, alpha: Boolean) {
        state.mask = (if (red) 1 else 0) or (if (green) 2 else 0) or (if (blue) 4 else 0) or (if (alpha) 8 else 0)
    }
}
