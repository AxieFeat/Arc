package arc.graphics

import arc.annotations.InternalApi
import arc.shader.ShaderInstance
import arc.texture.EmptyTexture
import arc.texture.Texture

/**
 * State belonging to one live native context, never to the currently selected numeric graphics names.
 *
 * @property generation Identity of the owning context lifetime.
 */
@InternalApi
class ImmediateContextState(val generation: Long) {

    private val owner = Thread.currentThread()
    private var scratchArray = 0
    private var framebuffer: FramebufferAccess? = null
    private var boundShader: ShaderInstance? = null
    private var boundTexture: Texture? = null

    internal var device: ImmediateGraphicsDevice? = null
    internal var capabilities: RenderCapabilities? = null
    internal val passes = ArrayDeque<AutoCloseable>()
    internal val shader: ShaderInstance get() = boundShader ?: EmptyShaderInstance
    internal var revision = 0L
        private set
    internal var texture: Texture
        get() = boundTexture ?: EmptyTexture
        set(value) {
            boundTexture = value
        }
    internal var releasing = false

    /**
     * Obtains the framebuffer service once for this live generation.
     *
     * @param create Factory capturing the owning context and render thread.
     *
     * @return The same service until this context is retired.
     *
     * @throws IllegalStateException If the caller is not the owner or the context is being released.
     */
    @Throws(IllegalStateException::class)
    fun framebufferAccess(create: () -> FramebufferAccess): FramebufferAccess {
        requireOwner()
        check(!releasing) { "Cannot inspect a context being released" }

        return framebuffer ?: create().also { framebuffer = it }
    }

    /**
     * Obtains the private legacy-draw vertex array once for this native context.
     *
     * @param create Factory that allocates the array.
     *
     * @return Owned vertex array name.
     *
     * @throws IllegalStateException If allocation does not produce a valid name.
     */
    @Throws(IllegalStateException::class)
    fun vertexArray(create: () -> Int): Int {
        if (scratchArray == 0) {
            scratchArray = create().also { check(it != 0) { "Could not create the immediate draw vertex array" } }
        }
        return scratchArray
    }

    /**
     * Releases only this context's private vertex array while it is current.
     *
     * @param delete Operation that deletes the owned array.
     */
    fun releaseVertexArray(delete: (Int) -> Unit) {
        val name = scratchArray
        scratchArray = 0
        if (name != 0) delete(name)
    }

    internal fun requireOwner() {
        check(Thread.currentThread() === owner) { "Graphics context operations require the creating render thread" }
    }

    internal fun recordShader(value: ShaderInstance) {
        boundShader = value
        ++revision
    }

    internal fun forget() {
        scratchArray = 0
        framebuffer = null
        device = null
        capabilities = null
        boundShader = null
        boundTexture = null
        ++revision
    }
}
