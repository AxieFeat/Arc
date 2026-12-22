package arc.graphics

import arc.shader.ShaderInstance
import arc.texture.EmptyTexture
import arc.texture.Texture

/**
 * Tracks bindings for backends that apply state immediately to the current native context.
 */
abstract class AbstractImmediateRenderContext : RenderContext {

    private var currentDevice: ImmediateGraphicsDevice? = null

    final override val device: ImmediateGraphicsDevice
        get() {
            val generation = resourceGeneration
            check(generation != 0L) { "A graphics context must be current" }
            return currentDevice?.takeIf { it.resourceGeneration == generation }
                ?: createDevice().also { currentDevice = it }
        }

    private val passes = ArrayDeque<AutoCloseable>()
    private var capabilityGeneration = 0L
    private var cachedCapabilities = RenderCapabilities(maxTextureUnits = 0)

    final override val capabilities: RenderCapabilities
        get() {
            val generation = resourceGeneration
            if (generation != capabilityGeneration) {
                cachedCapabilities = if (generation == 0L) RenderCapabilities(maxTextureUnits = 0) else queryCapabilities()
                capabilityGeneration = generation
            }
            return cachedCapabilities
        }

    private var bindingsGeneration = 0L
    private var shaderRevision = 0L
    private var currentShader: ShaderInstance = EmptyShaderInstance
    private var currentTexture: Texture = EmptyTexture

    final override var shader: ShaderInstance
        get() {
            synchronizeBindings()
            return currentShader
        }
        set(value) {
            synchronizeBindings()
            recordShader(value)
        }
    final override var texture: Texture
        get() {
            synchronizeBindings()
            return currentTexture
        }
        set(value) {
            synchronizeBindings()
            currentTexture = value
        }

    protected abstract fun createDevice(): ImmediateGraphicsDevice

    fun invalidate(id: Int) {
        currentDevice?.takeIf { it.resourceGeneration == resourceGeneration }?.invalidate(id)
    }

    fun releaseDevice() {
        currentDevice?.takeIf { it.resourceGeneration == resourceGeneration }?.close()
        currentDevice = null
    }

    protected abstract fun queryCapabilities(): RenderCapabilities

    protected abstract fun captureState(textureUnits: Set<Int>?): AutoCloseable

    final override fun beginScopedPass(textureUnits: Set<Int>?): AutoCloseable {
        val owner = Thread.currentThread()
        val generation = resourceGeneration
        check(generation != 0L) { "A graphics context must be current before opening a render pass" }
        val savedShader = shader
        val savedTexture = texture
        val state = captureState(textureUnits)
        var closed = false
        val pass = object : AutoCloseable {

            override fun close() {
                if (closed) return
                check(Thread.currentThread() === owner) { "A render pass must close on its creating thread" }
                check(passes.lastOrNull() === this) { "Render passes must close in reverse creation order" }
                try {
                    check(resourceGeneration == generation) { "The graphics context changed inside an open render pass" }
                    state.close()
                    shader = savedShader
                    texture = savedTexture
                } finally {
                    passes.removeLast()
                    closed = true
                }
            }
        }
        passes.addLast(pass)
        return pass
    }

    private fun synchronizeBindings() {
        val generation = resourceGeneration
        if (generation != bindingsGeneration) {
            bindingsGeneration = generation
            recordShader(EmptyShaderInstance)
            currentTexture = EmptyTexture
        }
    }

    private fun recordShader(value: ShaderInstance) {
        currentShader = value
        ++shaderRevision
    }

    final override fun bindShader(shader: ShaderInstance) {
        synchronizeBindings()
        val revision = shaderRevision
        if (shader === EmptyShaderInstance) {
            currentShader.unbind()
        } else {
            shader.bind()
        }
        // Native shaders publish after selecting their program and before invoking providers. A
        // provider can even re-select the original shader; comparing just the object would miss it.
        if (shaderRevision != revision) return
        // A custom shader need not publish through this context. Record it only after success,
        // and never carry a fallback assignment across a context change inside the callback.
        synchronizeBindings()
        if (shaderRevision == revision) recordShader(shader)
    }

    final override fun bindTexture(texture: Texture) {
        bindTexture(if (texture === EmptyTexture) null else texture, 0)
    }

    protected fun resetBindings() {
        shader.unbind()
        shader = EmptyShaderInstance
        texture.unbind()
        texture = EmptyTexture
    }
}
