package arc.vk.graphics

import arc.graphics.BlendState
import arc.graphics.ColorWriteMask
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.GeometryCapabilities
import arc.graphics.PixelRect
import arc.graphics.RasterState
import arc.graphics.RenderCapabilities
import arc.graphics.RenderContext
import arc.graphics.StencilState
import arc.graphics.TextureCapabilities
import arc.graphics.requireRaster
import arc.vk.VkApplication
import arc.vk.device.VulkanDevice
import arc.vk.util.VkUtils.asLimit

internal abstract class VkRasterContext(val gpu: VulkanDevice) : RenderContext {

    protected val window get() = VkApplication.window
    protected var screen: VulkanAttachments? = null
    private val limits = gpu.physical.limits
    private val linePolygons = gpu.physical.features.fillModeNonSolid()
    private val pointPolygons = linePolygons && (gpu.physical.profile.portability?.pointPolygons ?: true)
    protected abstract val encoder: VulkanEncoder

    final override val capabilities = RenderCapabilities(
        textures = TextureCapabilities(
            rgba8 = true,
            targets = true,
            depthSampling = true,
            hdr = gpu.physical.profile.hdr,
            maxSamples = gpu.physical.profile.samples,
            maxColors = minOf(limits.maxColorAttachments().asLimit(), limits.maxFragmentOutputAttachments().asLimit())
        ),
        geometry = GeometryCapabilities(
            maxBufferSize = Int.MAX_VALUE.toLong(),
            maxVertexBindings = limits.maxVertexInputBindings().asLimit(),
            maxVertexAttributes = limits.maxVertexInputAttributes().asLimit(),
            maxVertexStride = limits.maxVertexInputBindingStride().asLimit(),
            maxAttributeOffset = limits.maxVertexInputAttributeOffset().asLimit(),
            indexed = true,
            instancing = true,
            baseVertex = true,
            firstInstance = true,
            readback = true,
            maxIndirectDraws = if (gpu.physical.features.multiDrawIndirect()) limits.maxDrawIndirectCount().asLimit() else 1,
            indirectCount = gpu.physical.profile.indirectCount,
            indirectFirstInstance = gpu.physical.features.drawIndirectFirstInstance(),
            minVertexStrideAlignment = gpu.physical.profile.portability?.minVertexStrideAlignment ?: 1,
            triangleFans = gpu.physical.profile.portability?.triangleFans ?: true
        ),
        scopedPass = true,
        scissor = true,
        typedState = true,
        renderTargets = true,
        stencilMasks = true,
        nonSolidFill = linePolygons && pointPolygons,
        linePolygonMode = linePolygons,
        pointPolygonMode = pointPolygons,
        logicOperations = gpu.physical.features.logicOp(),
        compute = gpu.physical.profile.compute,
        stages = gpu.physical.stages,
        timestamps = gpu.physical.timestampBits > 0,
        accelerationStructures = gpu.physical.rays.enabled,
        rayQuery = gpu.physical.rays.query,
        rayPipeline = gpu.physical.rays.pipeline,
        maxStorageBuffers = minOf(limits.maxPerStageDescriptorStorageBuffers().asLimit(), limits.maxDescriptorSetStorageBuffers().asLimit()),
        maxStorageBufferRange = limits.maxStorageBufferRange().toUInt().toLong(),
        storageImages = gpu.physical.profile.storageImages,
        maxUniformBlockSize = limits.maxUniformBufferRange().asLimit(),
        maxTextureUnits = gpu.physical.maxTextureUnits,
        maxTextureDimension = minOf(
            limits.maxImageDimension2D().asLimit(), limits.maxFramebufferWidth().asLimit(), limits.maxFramebufferHeight().asLimit()
        )
    )

    var state = VulkanState()
        protected set
    var viewport = PixelRect(0, 0, window.width, window.height)
        protected set
    var scissor: PixelRect? = null
        private set
    val clearValue = FloatArray(4)

    protected abstract fun canDraw(): Boolean

    fun endPass() {
        encoder.endPass()
    }

    override fun clearColor(red: Float, green: Float, blue: Float, alpha: Float) {
        clearValue[0] = red
        clearValue[1] = green
        clearValue[2] = blue
        clearValue[3] = alpha
    }

    override fun clear(color: Boolean, depth: Boolean, stencil: Boolean) {
        if (canDraw()) encoder.clearing.clear(color, depth, stencil)
    }

    override fun setViewport(x: Int, y: Int, width: Int, height: Int) {
        require(width <= limits.maxViewportDimensions(0) && height <= limits.maxViewportDimensions(1))
        require(minOf(x, y) >= limits.viewportBoundsRange(0) && maxOf(x.toLong() + width, y.toLong() + height) <= limits.viewportBoundsRange(1))
        viewport = PixelRect(x, y, width, height)
    }

    override fun resetViewport() {
        viewport = screen?.bounds ?: PixelRect(0, 0, window.width, window.height)
    }

    override fun setScissor(rectangle: PixelRect?) {
        scissor = rectangle
    }

    override fun setBlend(state: BlendState) {
        this.state = this.state.copy(blend = state)
    }

    override fun setDepth(state: DepthState) {
        this.state = this.state.copy(depth = state)
    }

    override fun setCull(mode: CullMode) {
        state = state.copy(cull = mode)
    }

    override fun setRaster(state: RasterState) {
        capabilities.requireRaster(state)
        this.state = this.state.copy(raster = state)
    }

    override fun setStencil(state: StencilState) {
        this.state = this.state.copy(stencil = state)
    }

    override fun setColorWrite(mask: ColorWriteMask) {
        state = state.copy(mask = mask)
    }

    override fun colorMask(red: Boolean, green: Boolean, blue: Boolean, alpha: Boolean) {
        setColorWrite(ColorWriteMask(red, green, blue, alpha))
    }

    override fun depthMask(value: Boolean) {
        setDepth(state.depth.copy(writeEnabled = value))
    }

    override fun enableDepthTest() {
        setDepth(state.depth.copy(testEnabled = true))
    }

    override fun disableDepthTest() {
        setDepth(state.depth.copy(testEnabled = false))
    }

    override fun enableCull() {
        setCull(CullMode.BACK)
    }

    override fun disableCull() {
        setCull(CullMode.NONE)
    }

    override fun enableBlend() {
        setBlend(state.blend.copy(enabled = true))
    }

    override fun disableBlend() {
        setBlend(state.blend.copy(enabled = false))
    }
}
