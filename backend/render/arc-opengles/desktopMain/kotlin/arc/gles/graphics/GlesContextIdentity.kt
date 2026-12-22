package arc.gles.graphics

import arc.graphics.ImmediateContextRegistry
import arc.graphics.ImmediateContextState
import org.lwjgl.opengles.GLES
import org.lwjgl.opengles.GLESCapabilities

/** The host installs the original capabilities object each time it returns to a still-live context. */
internal object GlesContextIdentity {

    private val registry = ImmediateContextRegistry(Long.MIN_VALUE, ::installed)

    fun installed(): GLESCapabilities? = try {
        GLES.getCapabilities()
    } catch (_: IllegalStateException) {
        null
    }

    fun current(): Long = state()?.generation ?: 0L

    fun state(): ImmediateContextState? = registry.current()

    fun release(expected: ImmediateContextState?, cleanup: (ImmediateContextState) -> Unit) {
        registry.release(expected, cleanup)
    }

    fun abandon(key: GLESCapabilities, state: ImmediateContextState) {
        registry.abandon(key, state)
    }
}
