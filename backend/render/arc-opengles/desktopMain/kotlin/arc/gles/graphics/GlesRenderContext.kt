package arc.gles.graphics

import arc.gles.GlesApplication
import arc.gles.texture.GlesTextureBinding
import arc.graphics.AbstractDrawer
import arc.graphics.AbstractImmediateRenderContext
import arc.graphics.ImmediateContextState
import arc.graphics.BlendState
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.Drawer
import arc.graphics.GeometryDraw
import arc.graphics.PixelRect
import arc.graphics.RasterState
import arc.graphics.RenderTarget
import arc.graphics.StencilState
import arc.graphics.TextureSampler
import arc.graphics.TextureSampling
import arc.graphics.requireRaster
import arc.graphics.vertex.VertexBuffer
import arc.texture.EmptyTexture
import arc.texture.Texture
import org.lwjgl.opengles.GLES20
import org.lwjgl.opengles.GLES30
import org.lwjgl.opengles.GLES31

internal object GlesRenderContext : AbstractImmediateRenderContext(GlesContextIdentity::state) {

    override val resourceGeneration get() = GlesContextIdentity.current()

    override val drawer: Drawer = object : AbstractDrawer(this) {

        override fun drawGeometry(draw: GeometryDraw) = device.draw(draw)

        override fun drawVertices(buffer: VertexBuffer) {
            GlesVertexUploader.draw(buffer)
            device.statistics.recordDraw(1)
        }
    }

    fun releaseCurrent(expected: ImmediateContextState? = null) {
        GlesContextIdentity.release(expected) { state ->
            AutoCloseable { state.releaseVertexArray(GLES30::glDeleteVertexArrays) }.use { releaseDevice() }
        }
    }

    override fun createDevice() = GlesGraphicsDevice()

    override fun queryCapabilities() = glesCapabilities()

    override fun captureState(textureUnits: Set<Int>?): AutoCloseable = GlesRenderStateSnapshot(textureUnits)

    override fun setScissor(rectangle: PixelRect?) {
        glesToggle(GLES20.GL_SCISSOR_TEST, rectangle != null)
        rectangle?.let { GLES20.glScissor(it.x, it.y, it.width, it.height) }
    }

    override fun setRaster(state: RasterState) {
        val supported = capabilities
        supported.requireRaster(state)

        glesToggle(GLES30.GL_RASTERIZER_DISCARD, state.discard)
        glesToggle(GLES20.GL_SAMPLE_ALPHA_TO_COVERAGE, state.alphaToCoverage)
        glesToggle(GLES20.GL_SAMPLE_COVERAGE, state.sampleCoverage)
        if (supported.sampleMask) glesToggle(GLES31.GL_SAMPLE_MASK, state.sampleMask)
    }

    override fun setBlend(state: BlendState) {
        glesToggle(GLES20.GL_BLEND, state.enabled)
        GLES20.glBlendFuncSeparate(
            state.sourceColor.glesValue(), state.destinationColor.glesValue(),
            state.sourceAlpha.glesValue(), state.destinationAlpha.glesValue()
        )
        GLES30.glBlendEquationSeparate(state.colorEquation.glesValue(), state.alphaEquation.glesValue())
    }

    override fun setDepth(state: DepthState) {
        glesToggle(GLES20.GL_DEPTH_TEST, state.testEnabled)
        GLES20.glDepthMask(state.writeEnabled)
        GLES20.glDepthFunc(state.comparison.glesValue())
    }

    override fun setCull(mode: CullMode) {
        glesToggle(GLES20.GL_CULL_FACE, mode != CullMode.NONE)
        if (mode != CullMode.NONE) GLES20.glCullFace(
            when (mode) {
                CullMode.FRONT -> GLES20.GL_FRONT
                CullMode.BACK -> GLES20.GL_BACK
                CullMode.FRONT_AND_BACK -> GLES20.GL_FRONT_AND_BACK
                CullMode.NONE -> error("Disabled culling has no face")
            }
        )
    }

    override fun setStencil(state: StencilState) {
        glesToggle(GLES20.GL_STENCIL_TEST, state.enabled)
        GLES20.glStencilFunc(state.comparison.glesValue(), state.reference, state.compareMask)
        GLES20.glStencilMask(state.writeMask)
        GLES20.glStencilOp(state.stencilFail.glesValue(), state.depthFail.glesValue(), state.pass.glesValue())
    }

    override fun createRenderTarget(width: Int, height: Int, depthStencil: Boolean): RenderTarget =
        device.createRenderTarget(width, height, depthStencil)

    override fun createSampler(sampling: TextureSampling): TextureSampler =
        device.createSampler(sampling)

    override fun createRgbaTexture(width: Int, height: Int, rgba: ByteArray): Texture =
        device.createRgbaTexture(width, height, rgba)

    override fun bindSampler(sampler: TextureSampler?, unit: Int) {
        require(sampler == null || sampler is GlesTextureSampler) { "Sampler belongs to a different backend" }
        require(unit in 0 until capabilities.maxTextureUnits) { "Invalid texture unit $unit" }
        GLES30.glBindSampler(unit, sampler?.checkedId() ?: 0)
    }

    override fun bindTarget(target: RenderTarget?) {
        require(target == null || target is GlesRenderTarget) { "Render target belongs to a different backend" }
        if (target == null) GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        else target.bind()
    }

    override fun bindTexture(texture: Texture?, unit: Int) {
        require(unit in 0 until capabilities.maxTextureUnits) { "Invalid texture unit $unit" }
        require(texture == null || texture is GlesTextureBinding) { "Texture belongs to a different backend" }
        val id = texture?.checkedId() ?: 0

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
        if (unit == 0) this.texture = texture ?: EmptyTexture else GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    override fun beginFrame() {
        if (!GlesApplication.window.prepareFrame()) return

        clear(depth = true)
        resetViewport()
    }

    override fun endFrame() {
        resetBindings()
        if (GlesApplication.window.metrics.drawable) GlesApplication.window.swapBuffers()
    }

    override fun enableDepthTest() {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    override fun disableDepthTest() {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
    }

    override fun enableCull() {
        GLES20.glEnable(GLES20.GL_CULL_FACE)
    }

    override fun disableCull() {
        GLES20.glDisable(GLES20.GL_CULL_FACE)
    }

    override fun enableBlend() {
        GLES20.glEnable(GLES20.GL_BLEND)
    }

    override fun disableBlend() {
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    override fun colorMask(red: Boolean, green: Boolean, blue: Boolean, alpha: Boolean) {
        GLES20.glColorMask(red, green, blue, alpha)
    }

    override fun depthMask(value: Boolean) {
        GLES20.glDepthMask(value)
    }

    override fun setViewport(x: Int, y: Int, width: Int, height: Int) {
        GLES20.glViewport(x, y, width, height)
    }

    override fun resetViewport() {
        setViewport(0, 0, GlesApplication.window.width, GlesApplication.window.height)
    }

    override fun clearColor(red: Float, green: Float, blue: Float, alpha: Float) {
        GLES20.glClearColor(red, green, blue, alpha)
    }

    override fun clear(color: Boolean, depth: Boolean, stencil: Boolean) {
        if (depth) GLES20.glClearDepthf(1f)
        if (stencil) GLES20.glClearStencil(0)

        var mask = if (color) GLES20.GL_COLOR_BUFFER_BIT else 0
        if (depth) mask = mask or GLES20.GL_DEPTH_BUFFER_BIT
        if (stencil) mask = mask or GLES20.GL_STENCIL_BUFFER_BIT
        GLES20.glClear(mask)
    }
}
