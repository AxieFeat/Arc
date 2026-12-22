package arc.gl.graphics

import arc.graphics.ImmediateContextRegistry
import arc.graphics.ImmediateContextState
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GLCapabilities

/** The host installs the original capabilities object each time it returns to a still-live context. */
internal object GlContextIdentity {

    private val registry = ImmediateContextRegistry(0L, ::installed)

    fun installed(): GLCapabilities? = try {
        GL.getCapabilities()
    } catch (_: IllegalStateException) {
        null
    }

    fun current(): Long = state()?.generation ?: 0L

    fun state(): ImmediateContextState? = registry.current()

    fun release(expected: ImmediateContextState?, cleanup: (ImmediateContextState) -> Unit) {
        registry.release(expected, cleanup)
    }

    fun abandon(key: GLCapabilities, state: ImmediateContextState) {
        registry.abandon(key, state)
    }
}
