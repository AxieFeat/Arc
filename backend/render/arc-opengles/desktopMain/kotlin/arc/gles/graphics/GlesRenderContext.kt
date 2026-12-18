package arc.gles.graphics

import arc.gles.GlesApplication
import arc.gles.texture.GlesTextureBinding
import arc.graphics.AbstractDrawer
import arc.graphics.AbstractImmediateRenderContext
import arc.graphics.BlendState
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.Drawer
import arc.graphics.GeometryDraw
import arc.graphics.PixelRect
import arc.graphics.RasterState
import arc.graphics.RenderCapabilities
import arc.graphics.RenderTarget
import arc.graphics.StencilState
import arc.graphics.TextureCapabilities
import arc.graphics.TextureSampler
import arc.graphics.TextureSampling
import arc.graphics.requireRaster
import arc.graphics.vertex.VertexBuffer
import arc.texture.EmptyTexture
import arc.texture.Texture
import org.lwjgl.opengles.GLES.getCapabilities
import org.lwjgl.opengles.GLES20.GL_BACK
import org.lwjgl.opengles.GLES20.GL_BLEND
import org.lwjgl.opengles.GLES20.GL_COLOR_BUFFER_BIT
import org.lwjgl.opengles.GLES20.GL_CULL_FACE
import org.lwjgl.opengles.GLES20.GL_DEPTH_BUFFER_BIT
import org.lwjgl.opengles.GLES20.GL_DEPTH_TEST
import org.lwjgl.opengles.GLES20.GL_FRONT
import org.lwjgl.opengles.GLES20.GL_FRONT_AND_BACK
import org.lwjgl.opengles.GLES20.GL_MAX_TEXTURE_SIZE
import org.lwjgl.opengles.GLES20.GL_SAMPLE_ALPHA_TO_COVERAGE
import org.lwjgl.opengles.GLES20.GL_SAMPLE_COVERAGE
import org.lwjgl.opengles.GLES20.GL_SCISSOR_TEST
import org.lwjgl.opengles.GLES20.GL_STENCIL_BUFFER_BIT
import org.lwjgl.opengles.GLES20.GL_STENCIL_TEST
import org.lwjgl.opengles.GLES20.GL_TEXTURE0
import org.lwjgl.opengles.GLES20.GL_TEXTURE_2D
import org.lwjgl.opengles.GLES20.glActiveTexture
import org.lwjgl.opengles.GLES20.glBindTexture
import org.lwjgl.opengles.GLES20.glBlendFuncSeparate
import org.lwjgl.opengles.GLES20.glClear
import org.lwjgl.opengles.GLES20.glClearColor
import org.lwjgl.opengles.GLES20.glClearDepthf
import org.lwjgl.opengles.GLES20.glClearStencil
import org.lwjgl.opengles.GLES20.glColorMask
import org.lwjgl.opengles.GLES20.glCullFace
import org.lwjgl.opengles.GLES20.glDepthFunc
import org.lwjgl.opengles.GLES20.glDepthMask
import org.lwjgl.opengles.GLES20.glDisable
import org.lwjgl.opengles.GLES20.glEnable
import org.lwjgl.opengles.GLES20.glGetInteger
import org.lwjgl.opengles.GLES20.glScissor
import org.lwjgl.opengles.GLES20.glStencilFunc
import org.lwjgl.opengles.GLES20.glStencilMask
import org.lwjgl.opengles.GLES20.glStencilOp
import org.lwjgl.opengles.GLES20.glViewport
import org.lwjgl.opengles.GLES30.GL_FRAMEBUFFER
import org.lwjgl.opengles.GLES30.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS
import org.lwjgl.opengles.GLES30.GL_RASTERIZER_DISCARD
import org.lwjgl.opengles.GLES30.glBindFramebuffer
import org.lwjgl.opengles.GLES30.glBindSampler
import org.lwjgl.opengles.GLES30.glBlendEquationSeparate
import org.lwjgl.opengles.GLES31.GL_SAMPLE_MASK

internal object GlesRenderContext : AbstractImmediateRenderContext() {

    override val resourceGeneration get() = GlesContextIdentity.current()

    override val drawer: Drawer = object : AbstractDrawer(this) {

        override fun drawGeometry(draw: GeometryDraw) = device.draw(draw)

        override fun drawVertices(buffer: VertexBuffer) {
            GlesVertexUploader.draw(buffer)
            device.statistics.recordDraw(1)
        }
    }

    override fun createDevice() = GlesGraphicsDevice()

    override fun queryCapabilities() = RenderCapabilities(
        textures = TextureCapabilities(
            rgba8 = true,
            targets = true,
            depthSampling = true,
            hdr = getCapabilities().GL_EXT_color_buffer_half_float || getCapabilities().GL_EXT_color_buffer_float,
            maxColors = minOf(
                glGetInteger(org.lwjgl.opengles.GLES30.GL_MAX_COLOR_ATTACHMENTS),
                glGetInteger(org.lwjgl.opengles.GLES30.GL_MAX_DRAW_BUFFERS)
            ),
            maxSamples = if (glGetInteger(org.lwjgl.opengles.GLES30.GL_MAX_SAMPLES) >= 4) 4 else 1
        ),
        geometry = GlesGraphicsDevice.limits(),
        scopedPass = true,
        scissor = true,
        typedState = true,
        renderTargets = true,
        stencilMasks = true,
        maxTextureDimension = glGetInteger(GL_MAX_TEXTURE_SIZE),
        maxUniformBlockSize = glGetInteger(org.lwjgl.opengles.GLES30.GL_MAX_UNIFORM_BLOCK_SIZE),
        maxTextureUnits = glGetInteger(GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS),
        sampleCoverage = true,
        sampleMask = getCapabilities().GLES31,
    )

    override fun captureState(textureUnits: Set<Int>?): AutoCloseable = GlesRenderStateSnapshot(textureUnits)

    override fun setScissor(rectangle: PixelRect?) {
        glesToggle(GL_SCISSOR_TEST, rectangle != null)
        rectangle?.let { glScissor(it.x, it.y, it.width, it.height) }
    }

    override fun setRaster(state: RasterState) {
        val supported = capabilities
        supported.requireRaster(state)

        glesToggle(GL_RASTERIZER_DISCARD, state.discard)
        glesToggle(GL_SAMPLE_ALPHA_TO_COVERAGE, state.alphaToCoverage)
        glesToggle(GL_SAMPLE_COVERAGE, state.sampleCoverage)
        if (supported.sampleMask) glesToggle(GL_SAMPLE_MASK, state.sampleMask)
    }

    override fun setBlend(state: BlendState) {
        glesToggle(GL_BLEND, state.enabled)
        glBlendFuncSeparate(
            state.sourceColor.glesValue(), state.destinationColor.glesValue(),
            state.sourceAlpha.glesValue(), state.destinationAlpha.glesValue()
        )
        glBlendEquationSeparate(state.colorEquation.glesValue(), state.alphaEquation.glesValue())
    }

    override fun setDepth(state: DepthState) {
        glesToggle(GL_DEPTH_TEST, state.testEnabled)
        glDepthMask(state.writeEnabled)
        glDepthFunc(state.comparison.glesValue())
    }

    override fun setCull(mode: CullMode) {
        glesToggle(GL_CULL_FACE, mode != CullMode.NONE)
        if (mode != CullMode.NONE) glCullFace(
            when (mode) {
                CullMode.FRONT -> GL_FRONT
                CullMode.BACK -> GL_BACK
                CullMode.FRONT_AND_BACK -> GL_FRONT_AND_BACK
                CullMode.NONE -> error("Disabled culling has no face")
            }
        )
    }

    override fun setStencil(state: StencilState) {
        glesToggle(GL_STENCIL_TEST, state.enabled)
        glStencilFunc(state.comparison.glesValue(), state.reference, state.compareMask)
        glStencilMask(state.writeMask)
        glStencilOp(state.stencilFail.glesValue(), state.depthFail.glesValue(), state.pass.glesValue())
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
        glBindSampler(unit, sampler?.checkedId() ?: 0)
    }

    override fun bindTarget(target: RenderTarget?) {
        require(target == null || target is GlesRenderTarget) { "Render target belongs to a different backend" }
        if (target == null) glBindFramebuffer(GL_FRAMEBUFFER, 0)
        else target.bind()
    }

    override fun bindTexture(texture: Texture?, unit: Int) {
        require(unit in 0 until capabilities.maxTextureUnits) { "Invalid texture unit $unit" }
        require(texture == null || texture is GlesTextureBinding) { "Texture belongs to a different backend" }
        val id = texture?.checkedId() ?: 0

        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(GL_TEXTURE_2D, id)
        if (unit == 0) this.texture = texture ?: EmptyTexture else glActiveTexture(GL_TEXTURE0)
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
        glEnable(GL_DEPTH_TEST)
    }

    override fun disableDepthTest() {
        glDisable(GL_DEPTH_TEST)
    }

    override fun enableCull() {
        glEnable(GL_CULL_FACE)
    }

    override fun disableCull() {
        glDisable(GL_CULL_FACE)
    }

    override fun enableBlend() {
        glEnable(GL_BLEND)
    }

    override fun disableBlend() {
        glDisable(GL_BLEND)
    }

    override fun colorMask(red: Boolean, green: Boolean, blue: Boolean, alpha: Boolean) {
        glColorMask(red, green, blue, alpha)
    }

    override fun depthMask(value: Boolean) {
        glDepthMask(value)
    }

    override fun setViewport(x: Int, y: Int, width: Int, height: Int) {
        glViewport(x, y, width, height)
    }

    override fun resetViewport() {
        setViewport(0, 0, GlesApplication.window.width, GlesApplication.window.height)
    }

    override fun clearColor(red: Float, green: Float, blue: Float, alpha: Float) {
        glClearColor(red, green, blue, alpha)
    }

    override fun clear(color: Boolean, depth: Boolean, stencil: Boolean) {
        if (depth) glClearDepthf(1f)
        if (stencil) glClearStencil(0)

        var mask = if (color) GL_COLOR_BUFFER_BIT else 0
        if (depth) mask = mask or GL_DEPTH_BUFFER_BIT
        if (stencil) mask = mask or GL_STENCIL_BUFFER_BIT
        glClear(mask)
    }
}
