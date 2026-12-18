package arc.gl.graphics

import arc.gl.GlApplication
import arc.gl.texture.GlTextureBinding
import arc.graphics.AbstractDrawer
import arc.graphics.AbstractImmediateRenderContext
import arc.graphics.BlendState
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.Drawer
import arc.graphics.GeometryDraw
import arc.graphics.PixelRect
import arc.graphics.PolygonMode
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
import org.lwjgl.opengl.GL11.GL_BACK
import org.lwjgl.opengl.GL11.GL_BLEND
import org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT
import org.lwjgl.opengl.GL11.GL_COLOR_LOGIC_OP
import org.lwjgl.opengl.GL11.GL_CULL_FACE
import org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT
import org.lwjgl.opengl.GL11.GL_DEPTH_TEST
import org.lwjgl.opengl.GL11.GL_FILL
import org.lwjgl.opengl.GL11.GL_FRONT
import org.lwjgl.opengl.GL11.GL_FRONT_AND_BACK
import org.lwjgl.opengl.GL11.GL_LINE
import org.lwjgl.opengl.GL11.GL_MAX_TEXTURE_SIZE
import org.lwjgl.opengl.GL11.GL_POINT
import org.lwjgl.opengl.GL11.GL_SCISSOR_TEST
import org.lwjgl.opengl.GL11.GL_STENCIL_BUFFER_BIT
import org.lwjgl.opengl.GL11.GL_STENCIL_TEST
import org.lwjgl.opengl.GL11.GL_TEXTURE_2D
import org.lwjgl.opengl.GL11.glBindTexture
import org.lwjgl.opengl.GL11.glClear
import org.lwjgl.opengl.GL11.glClearColor
import org.lwjgl.opengl.GL11.glClearDepth
import org.lwjgl.opengl.GL11.glClearStencil
import org.lwjgl.opengl.GL11.glColorMask
import org.lwjgl.opengl.GL11.glCullFace
import org.lwjgl.opengl.GL11.glDepthFunc
import org.lwjgl.opengl.GL11.glDepthMask
import org.lwjgl.opengl.GL11.glDisable
import org.lwjgl.opengl.GL11.glEnable
import org.lwjgl.opengl.GL11.glGetInteger
import org.lwjgl.opengl.GL11.glPolygonMode
import org.lwjgl.opengl.GL11.glScissor
import org.lwjgl.opengl.GL11.glStencilFunc
import org.lwjgl.opengl.GL11.glStencilMask
import org.lwjgl.opengl.GL11.glStencilOp
import org.lwjgl.opengl.GL11.glViewport
import org.lwjgl.opengl.GL13.GL_SAMPLE_ALPHA_TO_COVERAGE
import org.lwjgl.opengl.GL13.GL_SAMPLE_COVERAGE
import org.lwjgl.opengl.GL13.GL_TEXTURE0
import org.lwjgl.opengl.GL13.glActiveTexture
import org.lwjgl.opengl.GL14.glBlendFuncSeparate
import org.lwjgl.opengl.GL20.GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS
import org.lwjgl.opengl.GL20.glBlendEquationSeparate
import org.lwjgl.opengl.GL30.GL_CLIP_DISTANCE0
import org.lwjgl.opengl.GL30.GL_FRAMEBUFFER
import org.lwjgl.opengl.GL30.GL_MAX_CLIP_DISTANCES
import org.lwjgl.opengl.GL30.GL_RASTERIZER_DISCARD
import org.lwjgl.opengl.GL30.glBindFramebuffer
import org.lwjgl.opengl.GL32.GL_SAMPLE_MASK
import org.lwjgl.opengl.GL33.glBindSampler

internal object GlRenderContext : AbstractImmediateRenderContext() {

    override val resourceGeneration get() = GlContextIdentity.current()

    override val drawer: Drawer = object : AbstractDrawer(this) {

        override fun drawGeometry(draw: GeometryDraw) = device.draw(draw)

        override fun drawVertices(buffer: VertexBuffer) {
            GlVertexUploader.draw(buffer)
            device.statistics.recordDraw(1)
        }
    }

    override fun createDevice() = GlGraphicsDevice()

    override fun queryCapabilities() = RenderCapabilities(
        textures = TextureCapabilities(
            rgba8 = true,
            targets = true,
            depthSampling = true,
            hdr = true,
            maxColors = minOf(
                glGetInteger(org.lwjgl.opengl.GL33C.GL_MAX_COLOR_ATTACHMENTS),
                glGetInteger(org.lwjgl.opengl.GL33C.GL_MAX_DRAW_BUFFERS)
            ),
            maxSamples = if (glGetInteger(org.lwjgl.opengl.GL33C.GL_MAX_SAMPLES) >= 4) 4 else 1
        ),
        geometry = GlGraphicsDevice.limits(),
        scopedPass = true,
        scissor = true,
        typedState = true,
        renderTargets = true,
        stencilMasks = true,
        maxTextureDimension = glGetInteger(GL_MAX_TEXTURE_SIZE),
        nonSolidFill = true,
        logicOperations = true,
        maxUniformBlockSize = glGetInteger(org.lwjgl.opengl.GL31.GL_MAX_UNIFORM_BLOCK_SIZE),
        maxTextureUnits = glGetInteger(GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS),
        sampleCoverage = true,
        sampleMask = true,
        maxClipDistances = glGetInteger(GL_MAX_CLIP_DISTANCES),
    )

    override fun captureState(textureUnits: Set<Int>?): AutoCloseable = GlRenderStateSnapshot(textureUnits)

    override fun setScissor(rectangle: PixelRect?) {
        glToggle(GL_SCISSOR_TEST, rectangle != null)
        rectangle?.let { glScissor(it.x, it.y, it.width, it.height) }
    }

    override fun setRaster(state: RasterState) {
        val supported = capabilities
        supported.requireRaster(state)

        glPolygonMode(
            GL_FRONT_AND_BACK, when (state.polygonMode) {
                PolygonMode.FILL -> GL_FILL
                PolygonMode.LINE -> GL_LINE
                PolygonMode.POINT -> GL_POINT
            }
        )
        glToggle(GL_RASTERIZER_DISCARD, state.discard)
        glToggle(GL_COLOR_LOGIC_OP, state.logicOperation)
        glToggle(GL_SAMPLE_ALPHA_TO_COVERAGE, state.alphaToCoverage)
        glToggle(GL_SAMPLE_COVERAGE, state.sampleCoverage)
        glToggle(GL_SAMPLE_MASK, state.sampleMask)
        for (index in 0 until supported.maxClipDistances) glToggle(GL_CLIP_DISTANCE0 + index, index in state.clipDistances)
    }

    override fun setBlend(state: BlendState) {
        glToggle(GL_BLEND, state.enabled)
        glBlendFuncSeparate(
            state.sourceColor.glValue(), state.destinationColor.glValue(),
            state.sourceAlpha.glValue(), state.destinationAlpha.glValue()
        )
        glBlendEquationSeparate(state.colorEquation.glValue(), state.alphaEquation.glValue())
    }

    override fun setDepth(state: DepthState) {
        glToggle(GL_DEPTH_TEST, state.testEnabled)
        glDepthMask(state.writeEnabled)
        glDepthFunc(state.comparison.glValue())
    }

    override fun setCull(mode: CullMode) {
        glToggle(GL_CULL_FACE, mode != CullMode.NONE)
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
        glToggle(GL_STENCIL_TEST, state.enabled)
        glStencilFunc(state.comparison.glValue(), state.reference, state.compareMask)
        glStencilMask(state.writeMask)
        glStencilOp(state.stencilFail.glValue(), state.depthFail.glValue(), state.pass.glValue())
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
        glBindSampler(unit, sampler?.checkedId() ?: 0)
    }

    override fun bindTarget(target: RenderTarget?) {
        require(target == null || target is GlRenderTarget) { "Render target belongs to a different backend" }
        if (target == null) glBindFramebuffer(GL_FRAMEBUFFER, 0)
        else target.bind()
    }

    override fun bindTexture(texture: Texture?, unit: Int) {
        require(unit in 0 until capabilities.maxTextureUnits) { "Invalid texture unit $unit" }
        require(texture == null || texture is GlTextureBinding) { "Texture belongs to a different backend" }
        val id = texture?.checkedId() ?: 0

        glActiveTexture(GL_TEXTURE0 + unit)
        glBindTexture(GL_TEXTURE_2D, id)
        if (unit == 0) this.texture = texture ?: EmptyTexture else glActiveTexture(GL_TEXTURE0)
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
        setViewport(0, 0, GlApplication.window.width, GlApplication.window.height)
    }

    override fun clearColor(red: Float, green: Float, blue: Float, alpha: Float) {
        glClearColor(red, green, blue, alpha)
    }

    override fun clear(color: Boolean, depth: Boolean, stencil: Boolean) {
        if (depth) glClearDepth(1.0)
        if (stencil) glClearStencil(0)

        var mask = if (color) GL_COLOR_BUFFER_BIT else 0
        if (depth) mask = mask or GL_DEPTH_BUFFER_BIT
        if (stencil) mask = mask or GL_STENCIL_BUFFER_BIT
        glClear(mask)
    }
}
