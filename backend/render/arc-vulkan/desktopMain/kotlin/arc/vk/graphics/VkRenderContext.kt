package arc.vk.graphics

import arc.graphics.AbstractDrawer
import arc.graphics.BlendState
import arc.graphics.ColorWriteMask
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.Drawer
import arc.graphics.EmptyShaderInstance
import arc.graphics.GeometryCapabilities
import arc.graphics.GeometryDraw
import arc.graphics.PixelRect
import arc.graphics.RasterState
import arc.graphics.RenderCapabilities
import arc.graphics.RenderContext
import arc.graphics.RenderTarget
import arc.graphics.StencilState
import arc.graphics.TextureCapabilities
import arc.graphics.TextureSampler
import arc.graphics.TextureSampling
import arc.graphics.requireRaster
import arc.graphics.vertex.VertexBuffer
import arc.shader.ShaderInstance
import arc.texture.EmptyTexture
import arc.texture.Texture
import arc.util.pattern.Cleanable
import arc.vk.VkApplication
import arc.vk.device.VulkanDevice
import arc.vk.graphics.vertex.VkVertexBuffer
import arc.vk.shader.VkShaderInstance
import arc.vk.shader.VkUniformBuffer
import arc.vk.texture.VkSampledTexture
import arc.vk.util.VkUtils.asLimit
import arc.vk.util.VkUtils.vkCheck
import arc.vk.window.VulkanSwapchain
import java.nio.ByteBuffer
import org.lwjgl.vulkan.KHRSwapchain.VK_ERROR_OUT_OF_DATE_KHR
import org.lwjgl.vulkan.KHRSwapchain.VK_SUBOPTIMAL_KHR
import org.lwjgl.vulkan.VK10.VK_NULL_HANDLE
import org.lwjgl.vulkan.VK10.vkDeviceWaitIdle

internal class VkRenderContext(
    val gpu: VulkanDevice,
    override val resourceGeneration: Long
) : RenderContext, Cleanable {

    private val window get() = VkApplication.window
    private val windowDrawable get() = window.metrics.drawable
    private val limits = gpu.physical.limits
    override val device = VkGraphicsDevice(this)

    override var surfaceGeneration = 0L
        private set

    override val capabilities = RenderCapabilities(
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
            indirectFirstInstance = gpu.physical.features.drawIndirectFirstInstance()
        ),
        scopedPass = true,
        scissor = true,
        typedState = true,
        renderTargets = true,
        stencilMasks = true,
        nonSolidFill = gpu.physical.features.fillModeNonSolid(),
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

    override var shader: ShaderInstance = EmptyShaderInstance
    override var texture: Texture = EmptyTexture

    override val drawer: Drawer = object : AbstractDrawer(this) {

        override fun drawGeometry(draw: GeometryDraw) {
            val current = shader as? VkShaderInstance ?: error("Bind a Vulkan shader before drawing")
            if (canDraw()) encoder.draw(current.program, draw)
        }

        override fun drawVertices(buffer: VertexBuffer) {
            require(buffer is VkVertexBuffer) { "Vertex buffer belongs to a different backend" }
            val current = shader as? VkShaderInstance ?: error("Bind a Vulkan shader before drawing")
            if (canDraw()) {
                encoder.draw(current.program, buffer)
                device.statistics.recordDraw(1)
            }
        }
    }

    internal val encoder = VulkanEncoder(this)
    private val passes = mutableMapOf<PassFormat, VulkanPass>()
    private val clearPasses = mutableMapOf<PassFormat, VulkanPass>()
    private val frames = mutableListOf<VulkanFrame>()
    private val scopes = ArrayDeque<Snapshot>()
    private val linear = lazy { VkTextureSampler(TextureSampling.LINEAR) }
    private val nearest = lazy { VkTextureSampler(TextureSampling.NEAREST) }
    private val repeating = lazy { VkTextureSampler(TextureSampling.LINEAR, repeat = true) }

    var frameIndex = 0
        private set
    private var previous: VulkanFrame? = null
    private var swapchain: VulkanSwapchain? = null
    private var invalid = false
    private var started = false
    private var screen: VulkanAttachments? = null
    val transferFrame: VulkanFrame
        get() {
            check(canDraw()) { "A drawable frame is required for buffer copies" }
            endPass()
            return frame
        }

    val frame get() = frames[frameIndex]

    var target: VkRenderTarget? = null
        private set
    val attachments: VulkanAttachments
        get() {
            target?.checkOpen()
            return target?.attachments ?: checkNotNull(screen)
        }

    var state = VulkanState()
        private set
    var viewport = PixelRect(0, 0, window.width, window.height)
        private set
    var scissor: PixelRect? = null
        private set
    val clearValue = FloatArray(4)
    val textureUnits = 0 until capabilities.maxTextureUnits
    private val textures = mutableMapOf<Int, VkSampledTexture>()
    private val samplers = mutableMapOf<Int, VkTextureSampler>()
    var vertexBuffer: VkVertexBuffer? = null
    var uniformBuffer: VkUniformBuffer? = null

    fun initialize() {
        repeat(FRAMES_IN_FLIGHT) { frames.add(VulkanFrame(gpu)) }
    }

    fun pass(format: PassFormat) = passes.getOrPut(format) { VulkanPass(gpu, format) }

    fun clearPass(pass: VulkanPass) = clearPasses.getOrPut(pass.config) {
        VulkanPass(gpu, pass.config, clear = true)
    }

    fun endPass() = encoder.endPass()

    private fun canDraw(): Boolean {
        gpu.checkThread()
        check(started) { "Call beginFrame() before drawing" }
        return screen != null
    }

    override fun beginFrame() {
        gpu.checkThread()
        check(!started) { "A frame is already in progress" }
        window.pollEvents()
        if (!windowDrawable) {
            // No new submissions will retire resources while the window is minimized.
            if (gpu.retirement != null) {
                frames.forEach { it.waitForFrame() }
                gpu.retirement = null
            }
            window.waitEvents()
            if (!windowDrawable) {
                started = true
                return
            }
        }

        frame.waitForFrame()
        val chain = acquire()
        started = true
        if (chain == null) return

        screen = frame.begin(chain, pass(PassFormat.SCREEN))
        encoder.reset()
        resetViewport()
        clear(depth = true)
    }

    override fun releaseSurface() {
        gpu.checkThread()
        check(!started) { "Finish the frame before releasing the surface" }
        if (VkApplication.surface == VK_NULL_HANDLE) return

        if (swapchain != null) {
            vkCheck(vkDeviceWaitIdle(gpu.handle), "Wait for presentation before releasing the surface")
            swapchain?.cleanup()
            swapchain = null
        }
        previous = null
        VkApplication.destroySurface()
    }

    private fun acquire(): VulkanSwapchain? {
        var chain = swapchain
        while (windowDrawable) {
            if (invalid || chain == null || !chain.matches(window)) {
                if (chain != null) vkCheck(vkDeviceWaitIdle(gpu.handle), "Wait for swapchain resize")
                if (VkApplication.surface == VK_NULL_HANDLE) VkApplication.createSurface()
                val replacement = VulkanSwapchain(gpu, window, VkApplication.surface, chain?.handle ?: VK_NULL_HANDLE)
                chain?.cleanup()
                chain = replacement
                swapchain = replacement
                surfaceGeneration++
                invalid = false
            }

            when (val result = chain.acquire(frame.available)) {
                VK_ERROR_OUT_OF_DATE_KHR -> {
                    invalid = true
                    window.pollEvents()
                    continue
                }
                VK_SUBOPTIMAL_KHR -> {
                    invalid = true
                }
                else -> {
                    vkCheck(result, "Acquire swapchain image")
                }
            }
            return chain
        }
        return null
    }

    override fun endFrame() {
        gpu.checkThread()
        check(started) { "No frame is in progress" }
        check(scopes.isEmpty()) { "Close all scoped passes before ending a frame" }

        if (screen != null) {
            endPass()
            val chain = checkNotNull(swapchain)
            frame.submit(chain)
            previous = frame
            frameIndex = (frameIndex + 1) % frames.size

            when (val result = chain.present()) {
                VK_ERROR_OUT_OF_DATE_KHR, VK_SUBOPTIMAL_KHR -> invalid = true
                else -> vkCheck(result, "Present frame")
            }
        }

        shader = EmptyShaderInstance
        texture = EmptyTexture
        target = null
        screen = null
        started = false
    }

    fun readPixels(save: (Int, Int, ByteBuffer) -> Unit) {
        gpu.checkThread()
        checkNotNull(previous) { "Present a frame before taking a screenshot" }.readPixels(save)
    }

    override fun beginScopedPass(textureUnits: Set<Int>?): AutoCloseable {
        gpu.checkThread()
        require(textureUnits == null || textureUnits.all { it in this.textureUnits }) { "Invalid texture unit" }
        return Snapshot().also { scopes.addLast(it) }
    }

    fun isBound(resource: VkRenderTarget): Boolean {
        return target === resource || scopes.any { it.savedTarget === resource }
    }

    override fun bindShader(shader: ShaderInstance) {
        gpu.checkThread()
        require(shader === EmptyShaderInstance || shader is VkShaderInstance) { "Shader belongs to a different backend" }
        shader.bind()
        this.shader = shader
    }

    override fun bindTexture(texture: Texture) {
        gpu.checkThread()
        require(texture === EmptyTexture || texture is VkSampledTexture) { "Texture belongs to a different backend" }
        texture.bind()
        this.texture = texture
    }

    override fun bindTexture(texture: Texture?, unit: Int) {
        gpu.checkThread()
        require(unit in textureUnits) { "Invalid texture unit $unit" }
        require(texture == null || texture is VkSampledTexture) { "Texture belongs to a different backend" }
        if (unit != 0) texture?.checkReadable()
        if (unit == 0) {
            bindTexture(texture ?: EmptyTexture)
        } else if (texture == null) {
            textures.remove(unit)
        } else {
            textures[unit] = texture
        }
    }

    fun texture(unit: Int): VkSampledTexture {
        val selected = if (unit == 0) texture as? VkSampledTexture else textures[unit]
        return checkNotNull(selected) { "No texture bound to unit $unit" }
    }

    override fun createRgbaTexture(width: Int, height: Int, rgba: ByteArray): Texture =
        device.createRgbaTexture(width, height, rgba)

    override fun createSampler(sampling: TextureSampling): TextureSampler =
        device.createSampler(sampling)

    override fun bindSampler(sampler: TextureSampler?, unit: Int) {
        gpu.checkThread()
        require(unit in textureUnits) { "Invalid texture unit $unit" }
        require(sampler == null || sampler is VkTextureSampler) { "Sampler belongs to a different backend" }
        sampler?.checkOpen()
        if (sampler == null) samplers.remove(unit) else samplers[unit] = sampler
    }

    fun sampler(unit: Int, texture: VkSampledTexture): VkTextureSampler {
        val sampler = samplers[unit] ?: when {
            texture.depth -> nearest.value
            texture.repeat -> repeating.value
            else -> linear.value
        }
        require(!texture.depth || sampler.sampling == TextureSampling.NEAREST) { "Depth requires nearest filtering" }
        sampler.checkOpen()
        return sampler
    }

    override fun createRenderTarget(width: Int, height: Int, depthStencil: Boolean): RenderTarget =
        device.createRenderTarget(width, height, depthStencil)

    override fun bindTarget(target: RenderTarget?) {
        gpu.checkThread()
        require(target == null || target is VkRenderTarget) { "Target belongs to a different backend" }
        target?.checkOpen()
        if (this.target !== target) endPass()
        this.target = target
    }

    override fun clearColor(red: Float, green: Float, blue: Float, alpha: Float) {
        clearValue[0] = red
        clearValue[1] = green
        clearValue[2] = blue
        clearValue[3] = alpha
    }

    override fun clear(color: Boolean, depth: Boolean, stencil: Boolean) {
        if (canDraw()) encoder.clear(color, depth, stencil)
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

    override fun depthMask(value: Boolean) = setDepth(state.depth.copy(writeEnabled = value))

    override fun enableDepthTest() = setDepth(state.depth.copy(testEnabled = true))

    override fun disableDepthTest() = setDepth(state.depth.copy(testEnabled = false))

    override fun enableCull() = setCull(CullMode.BACK)

    override fun disableCull() = setCull(CullMode.NONE)

    override fun enableBlend() = setBlend(state.blend.copy(enabled = true))

    override fun disableBlend() = setBlend(state.blend.copy(enabled = false))

    override fun cleanup() {
        gpu.checkThread()
        vkDeviceWaitIdle(gpu.handle)
        gpu.retirement = null
        frames.forEach { it.cleanup() }
        gpu.releaseResources()
        encoder.cleanup()
        passes.values.forEach { it.cleanup() }
        clearPasses.values.forEach { it.cleanup() }
        swapchain?.cleanup()
    }

    private inner class Snapshot : AutoCloseable {

        val savedTarget = target
        private val savedState = state
        private val savedViewport = viewport
        private val savedScissor = scissor
        private val savedShader = shader
        private val savedTexture = texture
        private val savedTextures = textures.toMap()
        private val savedSamplers = samplers.toMap()
        private val savedVertex = vertexBuffer
        private val savedUniform = uniformBuffer
        private val savedColor = clearValue.copyOf()
        private var closed = false

        override fun close() {
            if (closed) return

            gpu.checkThread()
            check(scopes.lastOrNull() === this) { "Render passes must close in reverse creation order" }
            scopes.removeLast()
            closed = true

            bindTarget(savedTarget)
            state = savedState
            viewport = savedViewport
            scissor = savedScissor
            shader = savedShader
            texture = savedTexture
            textures.clear()
            textures.putAll(savedTextures)
            samplers.clear()
            samplers.putAll(savedSamplers)
            vertexBuffer = savedVertex
            uniformBuffer = savedUniform
            savedColor.copyInto(clearValue)
        }
    }

    companion object {

        const val FRAMES_IN_FLIGHT = 2
    }
}
