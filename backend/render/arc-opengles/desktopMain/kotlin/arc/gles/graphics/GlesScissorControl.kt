package arc.gles.graphics

import org.lwjgl.opengles.GLES.getCapabilities
import org.lwjgl.opengles.GLES30 as GL
import org.lwjgl.opengles.NVViewportArray as NvViewport
import org.lwjgl.opengles.OESViewportArray as OesViewport

/** Scissor enables are per viewport on ES implementations with OES/NV viewport arrays. */
internal enum class GlesScissorControl {

    GLOBAL, OES, NV;

    fun enabled(index: Int): Boolean = when (this) {
        GLOBAL -> GL.glIsEnabled(GL.GL_SCISSOR_TEST)
        OES -> OesViewport.glIsEnablediOES(GL.GL_SCISSOR_TEST, index)
        NV -> NvViewport.glIsEnablediNV(GL.GL_SCISSOR_TEST, index)
    }

    fun set(index: Int, enabled: Boolean) {
        when (this) {
            GLOBAL -> {
                glesToggle(GL.GL_SCISSOR_TEST, enabled)
            }
            OES -> {
                if (enabled) OesViewport.glEnableiOES(GL.GL_SCISSOR_TEST, index) else OesViewport.glDisableiOES(GL.GL_SCISSOR_TEST, index)
            }
            NV -> {
                if (enabled) NvViewport.glEnableiNV(GL.GL_SCISSOR_TEST, index) else NvViewport.glDisableiNV(GL.GL_SCISSOR_TEST, index)
            }
        }
    }

    companion object {

        fun current(): GlesScissorControl {
            val capabilities = getCapabilities()
            return when {
                capabilities.GL_OES_viewport_array -> OES
                capabilities.GL_NV_viewport_array -> NV
                else -> GLOBAL
            }
        }
    }
}
