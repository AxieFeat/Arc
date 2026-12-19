package arc.d3d

import arc.ArcRuntime
import arc.graphics.FeaturePolicy
import arc.graphics.BlendState
import arc.graphics.CompareFunction
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.GeometryCapabilities
import arc.graphics.PixelRect
import arc.graphics.RenderCapabilities
import arc.graphics.RenderContext
import arc.graphics.RenderTarget
import arc.graphics.RgbaImage
import arc.graphics.TextureCapabilities
import arc.graphics.TextureSampler
import arc.graphics.TextureSampling
import arc.shader.ShaderInstance
import arc.texture.Texture
import arc.window.Win32Window

/** A program package contains HLSL for Direct3D 11 and precompiled DXIL for Direct3D 12. */
interface Direct3DContext : RenderContext {

    /** Byte offsets in b0 are expressed in 32-bit words. */
    fun program(owner: Class<*>, resource: String, constants: Map<String, Int>): ShaderInstance

    /** Reopen the current HWND, invalidating all resources from the previous device. */
    fun recreateDevice()
}

@Suppress("DataClassShouldBeImmutable") // Mutable state is copied once per pass.
internal data class D3dState(
    var target: D3dTarget? = null,
    var shader: D3dShader? = null,
    var texture: D3dTexture? = null,
    var sampler: D3dSampler? = null,
    var viewport: PixelRect? = null,
    var scissor: PixelRect? = null,
    var depth: DepthState = DepthState(writeEnabled = true),
    var blend: Boolean = false,
    var cull: CullMode = CullMode.NONE,
    var mask: Int = 15,
    var red: Float = 0f,
    var green: Float = 0f,
    var blue: Float = 0f,
    var alpha: Float = 0f
)

@Suppress("MagicNumber")
internal class D3dContext(
    private val window: Win32Window,
    val driver: String,
    val bridge: D3dBridge,
    override val resourceGeneration: Long,
    private val reopen: () -> Unit
) : Direct3DContext {

    private val thread = Thread.currentThread()
    private var active = true
    private var frame = false
    private var drawable = false
    private var next = 0
    private val passes = ArrayDeque<D3dState>()
    var state = D3dState()
        private set
    var width = 0
        private set
    var height = 0
        private set
    override var surfaceGeneration = 0L
        private set

    private val downlevel = bridge.downlevel()
    private val features = (bridge as? DxrBridge)?.rayFeatures() ?: 0
    private val query = features and 1 != 0 && ArcRuntime.requested("rayQuery") != FeaturePolicy.DISABLED
    private val pipeline = features and 2 != 0 && ArcRuntime.requested("rayPipeline") != FeaturePolicy.DISABLED

    override val capabilities = RenderCapabilities(
        rayQuery = query, rayPipeline = pipeline, accelerationStructures = query || pipeline, storageImages = query || pipeline,
        scopedPass = true, scissor = true, renderTargets = true, maxTextureDimension = if (downlevel) 8192 else 16384,
        geometry = GeometryCapabilities(
            maxBufferSize = 128L * 1024 * 1024, maxVertexBindings = 2, maxVertexAttributes = if (downlevel) 16 else 32,
            maxVertexStride = 2048, maxAttributeOffset = 2047, indexed = true, instancing = true,
            baseVertex = true, firstInstance = true, readback = true,
            maxIndirectDraws = if (downlevel) 0 else 1, indirectFirstInstance = !downlevel
        ),
        compute = !downlevel, maxStorageBuffers = if (downlevel) 0 else 8,
        maxStorageBufferRange = if (downlevel) 0L else 128L * 1024 * 1024,
        textures = TextureCapabilities(rgba8 = true, targets = true)
    )

    override val device = D3dDevice(this)
    override val drawer = D3dDrawer(this)
    override val shader get() = checkNotNull(state.shader) { "Bind a Direct3D program first" }
    override val texture get() = checkNotNull(state.texture) { "No bound texture" }

    fun checkActive() {
        check(thread === Thread.currentThread() && active) { "Stale Direct3D generation or incorrect render thread" }
    }

    fun checkFrame() {
        checkActive()
        check(frame && drawable) { "No drawable frame" }
    }

    fun checkIdle() {
        checkActive()
        check(!frame) { "Finish the frame first" }
    }

    fun checkFree(target: D3dTarget) {
        if (!active) return
        checkActive()
        fun D3dState.references() = this.target === target || texture === target.colorTexture
        check(!state.references() && passes.none { it.references() }) { "Target is referenced by a pass" }
    }

    fun invalidate() {
        checkActive()
        active = false
    }

    fun allocate(): Int {
        checkActive()
        check(next < Int.MAX_VALUE)
        return ++next
    }

    fun release(id: Int) {
        if (!active) return
        checkActive()
        bridge.release(id)
    }

    override fun recreateDevice() {
        checkIdle()
        reopen()
    }

    override fun program(owner: Class<*>, resource: String, constants: Map<String, Int>): ShaderInstance {
        fun read(extension: String) = checkNotNull(owner.getResourceAsStream("$resource.$extension")) {
            "Missing shader variant $resource.$extension"
        }.use { it.readBytes() }

        checkActive()
        val source = if (driver == "d3d11") read("hlsl") else null
        return D3dShader(this, source ?: read("vs.dxil"), source ?: read("ps.dxil"), constants)
    }

    override fun beginFrame() {
        checkIdle()
        val metrics = window.metrics
        drawable = metrics.drawable
        if (drawable) {
            val w = metrics.framebufferWidth
            val h = metrics.framebufferHeight
            bridge.begin(w, h)
            if (width != w || height != h) surfaceGeneration++
            width = w
            height = h
        }
        frame = true
    }

    override fun endFrame() {
        checkActive()
        check(frame && passes.isEmpty()) { "Unbalanced frame or scoped pass" }
        frame = false
        if (drawable) bridge.present(window.isVsync)
    }

    fun capture(): RgbaImage {
        checkIdle()
        check(drawable)
        return RgbaImage(width, height, bridge.capture())
    }

    override fun beginScopedPass(textureUnits: Set<Int>?): AutoCloseable {
        checkFrame()
        require(textureUnits == null || textureUnits.all { it == 0 })
        val snapshot = state.copy()
        passes.addLast(snapshot)
        return AutoCloseable {
            checkFrame()
            check(passes.lastOrNull() === snapshot) { "Close child passes first" }
            state = passes.removeLast()
        }
    }

    override fun bindShader(shader: ShaderInstance) {
        checkActive()
        require(shader is D3dShader && shader.context === this)
        shader.checkCompiled()
        state.shader = shader
    }

    override fun bindTexture(texture: Texture) = bindTexture(texture, 0)

    override fun bindTexture(texture: Texture?, unit: Int) {
        checkActive()
        require(unit == 0 && (texture == null || texture is D3dTexture && texture.context === this && texture.id != 0))
        state.texture = texture
    }

    override fun bindSampler(sampler: TextureSampler?, unit: Int) {
        checkActive()
        require(unit == 0 && (sampler == null || sampler is D3dSampler && sampler.context === this && !sampler.closed))
        state.sampler = sampler
    }

    override fun bindTarget(target: RenderTarget?) {
        checkActive()
        require(target == null || target is D3dTarget && target.context === this && target.colorTexture.id != 0)
        state.target = target
    }

    override fun createSampler(sampling: TextureSampling) = device.createSampler(sampling)

    override fun createRgbaTexture(width: Int, height: Int, rgba: ByteArray) = device.createRgbaTexture(width, height, rgba)

    override fun createRenderTarget(width: Int, height: Int, depthStencil: Boolean) = device.createRenderTarget(width, height, depthStencil)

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

    override fun enableDepthTest() = setDepth(state.depth.copy(testEnabled = true))

    override fun disableDepthTest() = setDepth(state.depth.copy(testEnabled = false))

    override fun depthMask(value: Boolean) = setDepth(state.depth.copy(writeEnabled = value))

    override fun setCull(mode: CullMode) {
        state.cull = mode
    }

    override fun enableCull() = setCull(CullMode.BACK)

    override fun disableCull() = setCull(CullMode.NONE)

    override fun setBlend(state: BlendState) {
        require(!state.enabled || state == BlendState.PREMULTIPLIED_ALPHA)
        this.state.blend = state.enabled
    }

    override fun enableBlend() = setBlend(BlendState.PREMULTIPLIED_ALPHA)

    override fun disableBlend() = setBlend(BlendState.DISABLED)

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
