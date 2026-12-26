package arc.gl.graphics

import arc.gl.GlApplication
import arc.gl.texture.GlTextureBinding
import arc.graphics.AbstractDrawer
import arc.graphics.AbstractImmediateRenderContext
import arc.graphics.ImmediateContextState
import arc.graphics.BlendState
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.Drawer
import arc.graphics.FramebufferAccess
import arc.graphics.GeometryDraw
import arc.graphics.PixelRect
import arc.graphics.RasterState
import arc.graphics.RenderTarget
import arc.graphics.StencilState
import arc.graphics.TextureSampler
import arc.graphics.TextureSampling
import arc.graphics.vertex.VertexBuffer
import arc.texture.EmptyTexture
import arc.texture.Texture
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL13
import org.lwjgl.opengl.GL14
import org.lwjgl.opengl.GL20
import org.lwjgl.opengl.GL30
import org.lwjgl.opengl.GL33

internal object GlRenderContext : AbstractImmediateRenderContext(GlContextIdentity::state) {

    override val framebuffer: FramebufferAccess?
        get() {
            if (GlContextIdentity.installed()?.OpenGL41 != true) return null

            return GlContextIdentity.state()?.framebufferAccess(::GlFramebufferAccess)
        }

    override val resourceGeneration get() = GlContextIdentity.current()

    override val drawer: Drawer = object : AbstractDrawer(this) {

        override fun drawGeometry(draw: GeometryDraw) = device.draw(draw)

        override fun drawVertices(buffer: VertexBuffer) {
            GlVertexUploader.draw(buffer)
            device.statistics.recordDraw(1)
        }
    }

    fun releaseCurrent(expected: ImmediateContextState? = null) {
        GlContextIdentity.release(expected) { state ->
            AutoCloseable { state.releaseVertexArray(GL30::glDeleteVertexArrays) }.use { releaseDevice() }
        }
    }

    override fun createDevice() = GlGraphicsDevice()

    override fun queryCapabilities() = glCapabilities()

    override fun captureState(textureUnits: Set<Int>?): AutoCloseable = GlRenderStateSnapshot.capture(textureUnits)

    override fun setScissor(rectangle: PixelRect?) {
        glToggle(GL11.GL_SCISSOR_TEST, rectangle != null)
        rectangle?.let { GL11.glScissor(it.x, it.y, it.width, it.height) }
    }

    override fun setRaster(state: RasterState) {
        applyGlRaster(capabilities, state)
    }

    override fun setBlend(state: BlendState) {
        glToggle(GL11.GL_BLEND, state.enabled)
        GL14.glBlendFuncSeparate(
            state.sourceColor.glValue(), state.destinationColor.glValue(),
            state.sourceAlpha.glValue(), state.destinationAlpha.glValue()
        )
        GL20.glBlendEquationSeparate(state.colorEquation.glValue(), state.alphaEquation.glValue())
    }

    override fun setDepth(state: DepthState) {
        glToggle(GL11.GL_DEPTH_TEST, state.testEnabled)
        GL11.glDepthMask(state.writeEnabled)
        GL11.glDepthFunc(state.comparison.glValue())
    }

    override fun setCull(mode: CullMode) {
        glToggle(GL11.GL_CULL_FACE, mode != CullMode.NONE)
        if (mode != CullMode.NONE) GL11.glCullFace(
            when (mode) {
                CullMode.FRONT -> GL11.GL_FRONT
                CullMode.BACK -> GL11.GL_BACK
                CullMode.FRONT_AND_BACK -> GL11.GL_FRONT_AND_BACK
                CullMode.NONE -> error("Disabled culling has no face")
            }
        )
    }

    override fun setStencil(state: StencilState) {
        glToggle(GL11.GL_STENCIL_TEST, state.enabled)
        GL11.glStencilFunc(state.comparison.glValue(), state.reference, state.compareMask)
        GL11.glStencilMask(state.writeMask)
        GL11.glStencilOp(state.stencilFail.glValue(), state.depthFail.glValue(), state.pass.glValue())
    }

    override fun createRenderTarget(width: Int, height: Int, depthStencil: Boolean): RenderTarget =
        device.createRenderTarget(width, height, depthStencil)

    override fun createSampler(sampling: TextureSampling): TextureSampler =
        device.createSampler(sampling)

    override fun createRgbaTexture(width: Int, height: Int, rgba: ByteArray): Texture =
        device.createRgbaTexture(width, height, rgba)

    override fun bindSampler(sampler: TextureSampler?, unit: Int) {
        require(sampler == null || sampler is GlTextureSampler) { "Sampler belongs to a different backend" }
        require(unit in 0 until capabilities.maxTextureUnits) { "Invalid texture unit $unit" }
        GL33.glBindSampler(unit, sampler?.checkedId() ?: 0)
    }

    override fun bindTarget(target: RenderTarget?) {
        require(target == null || target is GlRenderTarget) { "Render target belongs to a different backend" }
        if (target == null) GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0)
        else target.bind()
    }

    override fun bindTexture(texture: Texture?, unit: Int) {
        require(unit in 0 until capabilities.maxTextureUnits) { "Invalid texture unit $unit" }
        require(texture == null || texture is GlTextureBinding) { "Texture belongs to a different backend" }
        val id = texture?.checkedId() ?: 0

        GL13.glActiveTexture(GL13.GL_TEXTURE0 + unit)
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id)
        if (unit == 0) this.texture = texture ?: EmptyTexture else GL13.glActiveTexture(GL13.GL_TEXTURE0)
    }

    override fun beginFrame() {
        if (!GlApplication.window.prepareFrame()) return

        clear(depth = true)
        resetViewport()
    }

    override fun endFrame() {
        resetBindings()
        if (GlApplication.window.metrics.drawable) GlApplication.window.swapBuffers()
    }

    override fun enableDepthTest() {
        GL11.glEnable(GL11.GL_DEPTH_TEST)
    }

    override fun disableDepthTest() {
        GL11.glDisable(GL11.GL_DEPTH_TEST)
    }

    override fun enableCull() {
        GL11.glEnable(GL11.GL_CULL_FACE)
    }

    override fun disableCull() {
        GL11.glDisable(GL11.GL_CULL_FACE)
    }

    override fun enableBlend() {
        GL11.glEnable(GL11.GL_BLEND)
    }

    override fun disableBlend() {
        GL11.glDisable(GL11.GL_BLEND)
    }

    override fun colorMask(red: Boolean, green: Boolean, blue: Boolean, alpha: Boolean) {
        GL11.glColorMask(red, green, blue, alpha)
    }

    override fun depthMask(value: Boolean) {
        GL11.glDepthMask(value)
    }

    override fun setViewport(x: Int, y: Int, width: Int, height: Int) {
        GL11.glViewport(x, y, width, height)
    }

    override fun resetViewport() {
        setViewport(0, 0, GlApplication.window.width, GlApplication.window.height)
    }

    override fun clearColor(red: Float, green: Float, blue: Float, alpha: Float) {
        GL11.glClearColor(red, green, blue, alpha)
    }

    override fun clear(color: Boolean, depth: Boolean, stencil: Boolean) {
        if (depth) GL11.glClearDepth(1.0)
        if (stencil) GL11.glClearStencil(0)

        var mask = if (color) GL11.GL_COLOR_BUFFER_BIT else 0
        if (depth) mask = mask or GL11.GL_DEPTH_BUFFER_BIT
        if (stencil) mask = mask or GL11.GL_STENCIL_BUFFER_BIT
        GL11.glClear(mask)
    }
}
