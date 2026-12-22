package arc.d3d

import arc.ArcRuntime
import arc.graphics.FeaturePolicy
import arc.graphics.GeometryCapabilities
import arc.graphics.RenderCapabilities
import arc.graphics.RenderTarget
import arc.graphics.RgbaImage
import arc.graphics.TextureCapabilities
import arc.graphics.TextureSampler
import arc.graphics.TextureSampling
import arc.shader.ShaderInstance
import arc.texture.Texture
import arc.window.Win32Window

@Suppress("MagicNumber") // Numeric slots match the Direct3D bridge and shader layout.
internal class D3dContext(
    private val window: Win32Window,
    val driver: String,
    override val bridge: D3dBridge,
    override val resourceGeneration: Long,
    private val reopen: () -> Unit
) : D3dRasterContext() {

    private val thread = Thread.currentThread()
    private var active = true
    private var frame = false
    private var drawable = false
    private var next = 0
    private val passes = ArrayDeque<D3dState>()
    override var state = D3dState()
        get() {
            checkActive()
            return field
        }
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

    val uploads = D3dUploads(bridge)

    override val device = D3dDevice(this)
    override val drawer = D3dDrawer(this)
    override val shader get() = checkNotNull(state.shader) { "Bind a Direct3D program first" }
    override val texture get() = checkNotNull(state.texture) { "No bound texture" }

    fun checkActive() {
        check(thread === Thread.currentThread() && active) { "Stale Direct3D generation or incorrect render thread" }
    }

    override fun checkFrame() {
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
        check(!state.references(target) && passes.none { it.references(target) }) { "Target is referenced by a pass" }
    }

    private fun D3dState.references(target: D3dTarget) = this.target === target || texture === target.colorTexture

    fun invalidate() {
        checkActive()
        passes.clear()
        uploads.clear()
        state = D3dState()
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
        checkActive()
        val source = if (driver == "d3d11") read(owner, resource, "hlsl") else null
        return D3dShader(this, source ?: read(owner, resource, "vs.dxil"), source ?: read(owner, resource, "ps.dxil"), constants)
    }

    private fun read(owner: Class<*>, resource: String, extension: String) = checkNotNull(owner.getResourceAsStream("$resource.$extension")) {
        "Missing shader variant $resource.$extension"
    }.use { it.readBytes() }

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
        var pending: D3dState? = snapshot
        return AutoCloseable {
            check(thread === Thread.currentThread()) { "Close the pass on its render thread" }
            val saved = pending ?: return@AutoCloseable
            if (!active) {
                pending = null
                error("Scoped pass belongs to an inactive Direct3D context")
            }
            checkFrame()
            check(passes.lastOrNull() === saved) { "Close child passes first" }
            state = passes.removeLast()
            pending = null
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

}
