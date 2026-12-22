package arc.graphics

import arc.shader.ShaderInstance
import arc.texture.EmptyTexture
import arc.texture.Texture

/**
 * Tracks bindings for backends that apply state immediately to the current native context.
 *
 * @param nativeState Supplies the state for a live native key. The no-argument constructor
 * retains generation-based tracking for implementations that do not supply native keys.
 */
abstract class AbstractImmediateRenderContext(
    private val nativeState: (() -> ImmediateContextState?)? = null,
) : RenderContext {

    private val fallback = ThreadLocal<ImmediateContextState>()

    final override val device: ImmediateGraphicsDevice
        get() {
            val state = state()
            check(state.generation != 0L) { "A graphics context must be current" }
            return state.device ?: createDevice().also { state.device = it }
        }

    final override val capabilities: RenderCapabilities
        get() {
            val state = state()
            if (state.generation == 0L) return NO_CAPABILITIES
            return state.capabilities ?: queryCapabilities().also { state.capabilities = it }
        }

    final override var shader: ShaderInstance
        get() = state().shader
        set(value) {
            state().recordShader(value)
        }

    final override var texture: Texture
        get() = state().texture
        set(value) {
            state().texture = value
        }

    protected abstract fun createDevice(): ImmediateGraphicsDevice

    fun invalidate(id: Int) {
        state().device?.invalidate(id)
    }

    fun releaseDevice() {
        val state = state()
        // Device cleanup validates buffers through the context; detach only after it has finished.
        try {
            state.device?.close()
        } finally {
            state.device = null
        }
    }

    protected abstract fun queryCapabilities(): RenderCapabilities

    protected abstract fun captureState(textureUnits: Set<Int>?): AutoCloseable

    final override fun beginScopedPass(textureUnits: Set<Int>?): AutoCloseable {
        val owner = state()
        check(owner.generation != 0L) { "A graphics context must be current before opening a render pass" }
        val savedShader = owner.shader
        val savedTexture = owner.texture
        val snapshot = captureState(textureUnits)
        var closed = false
        val pass = object : AutoCloseable {

            override fun close() {
                if (closed) return
                owner.requireOwner()
                check(owner.passes.lastOrNull() === this) { "Render passes must close in reverse creation order" }
                try {
                    check(state() === owner) { "The graphics context changed inside an open render pass" }
                    snapshot.close()
                    owner.recordShader(savedShader)
                    owner.texture = savedTexture
                } finally {
                    owner.passes.removeLast()
                    closed = true
                }
            }
        }
        owner.passes.addLast(pass)
        return pass
    }

    final override fun bindShader(shader: ShaderInstance) {
        val owner = state()
        val revision = owner.revision
        if (shader === EmptyShaderInstance) {
            owner.shader.unbind()
        } else {
            shader.bind()
        }
        // Native shaders publish before invoking providers. A custom shader need not publish;
        // never override a provider's reselection or assign a result to another context.
        if (owner.revision == revision && state() === owner) owner.recordShader(shader)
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

    private fun state(): ImmediateContextState {
        val lookup = nativeState
        return if (lookup == null) fallback(resourceGeneration) else lookup() ?: fallback(0L)
    }

    private fun fallback(generation: Long): ImmediateContextState {
        val previous = fallback.get()
        if (previous != null && previous.generation == generation) return previous
        return ImmediateContextState(generation).also { fallback.set(it) }
    }

    private companion object {

        val NO_CAPABILITIES = RenderCapabilities(maxTextureUnits = 0)
    }
}
