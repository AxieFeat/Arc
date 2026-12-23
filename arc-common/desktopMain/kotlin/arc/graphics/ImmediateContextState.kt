package arc.graphics

import arc.annotations.InternalApi
import arc.shader.ShaderInstance
import arc.texture.EmptyTexture
import arc.texture.Texture

/** State belonging to one live native context, never to the currently selected numeric GL names. */
@InternalApi
class ImmediateContextState(val generation: Long) {

    private val owner = Thread.currentThread()
    private var scratchArray = 0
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

    /** Obtains the private legacy-draw VAO once for this native context. */
    fun vertexArray(create: () -> Int): Int {
        if (scratchArray == 0) {
            scratchArray = create().also { check(it != 0) { "Could not create the immediate draw vertex array" } }
        }
        return scratchArray
    }

    /** Releases only this context's private VAO while that context is current. */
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
        device = null
        capabilities = null
        boundShader = null
        boundTexture = null
        ++revision
    }
}
