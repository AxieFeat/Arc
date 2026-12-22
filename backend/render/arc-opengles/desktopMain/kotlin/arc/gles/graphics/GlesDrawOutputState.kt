package arc.gles.graphics

import arc.graphics.IndexedDrawOutputs
import org.lwjgl.opengles.EXTDrawBuffersIndexed as EXT
import org.lwjgl.opengles.GLES.getCapabilities
import org.lwjgl.opengles.GLES30 as GL
import org.lwjgl.opengles.GLES32
import org.lwjgl.opengles.OESDrawBuffersIndexed as OES
import org.lwjgl.system.MemoryStack

/** Independent draw-buffer state is core in ES 3.2 and optional on earlier ES 3.x contexts. */
internal class GlesDrawOutputState {

    private enum class Api { CORE, EXTENSION, OES_EXTENSION, GLOBAL }

    private val api = getCapabilities().let { capabilities ->
        when {
            capabilities.GLES32 -> Api.CORE
            capabilities.GL_EXT_draw_buffers_indexed -> Api.EXTENSION
            capabilities.GL_OES_draw_buffers_indexed -> Api.OES_EXTENSION
            else -> Api.GLOBAL
        }
    }

    private val state = MemoryStack.stackPush().use { stack ->
        val indexed = api != Api.GLOBAL
        val scratch = stack.mallocInt(4)
        IndexedDrawOutputs.capture(
            count = if (indexed) GL.glGetInteger(GL.GL_MAX_DRAW_BUFFERS) else 1,
            indexedBlend = indexed,
            enable = ::blendEnabled,
            colorMask = { index ->
                if (indexed) GL.glGetIntegeri_v(GL.GL_COLOR_WRITEMASK, index, scratch) else GL.glGetIntegerv(GL.GL_COLOR_WRITEMASK, scratch)
                IndexedDrawOutputs.colorBits(scratch)
            },
            parameter = { index, component ->
                if (index < 0) GL.glGetIntegerv(PARAMETERS[component], scratch)
                else GL.glGetIntegeri_v(PARAMETERS[component], index, scratch)
                scratch[0]
            },
        )
    }

    fun restore() {
        state.restore(::enable, ::colorMask, ::blend, ::equation)
    }

    private fun blendEnabled(index: Int): Boolean = when (api) {
        Api.CORE -> GLES32.glIsEnabledi(GL.GL_BLEND, index)
        Api.EXTENSION -> EXT.glIsEnablediEXT(GL.GL_BLEND, index)
        Api.OES_EXTENSION -> OES.glIsEnablediOES(GL.GL_BLEND, index)
        Api.GLOBAL -> GL.glIsEnabled(GL.GL_BLEND)
    }

    private fun enable(index: Int, enabled: Boolean) {
        if (index < 0) {
            glesToggle(GL.GL_BLEND, enabled)
            return
        }
        when (api) {
            Api.CORE -> if (enabled) GLES32.glEnablei(GL.GL_BLEND, index) else GLES32.glDisablei(GL.GL_BLEND, index)
            Api.EXTENSION -> if (enabled) EXT.glEnableiEXT(GL.GL_BLEND, index) else EXT.glDisableiEXT(GL.GL_BLEND, index)
            Api.OES_EXTENSION -> if (enabled) OES.glEnableiOES(GL.GL_BLEND, index) else OES.glDisableiOES(GL.GL_BLEND, index)
            Api.GLOBAL -> missingIndexed()
        }
    }

    private fun colorMask(index: Int, red: Boolean, green: Boolean, blue: Boolean, alpha: Boolean) {
        if (index < 0) {
            GL.glColorMask(red, green, blue, alpha)
            return
        }
        when (api) {
            Api.CORE -> GLES32.glColorMaski(index, red, green, blue, alpha)
            Api.EXTENSION -> EXT.glColorMaskiEXT(index, red, green, blue, alpha)
            Api.OES_EXTENSION -> OES.glColorMaskiOES(index, red, green, blue, alpha)
            Api.GLOBAL -> missingIndexed()
        }
    }

    private fun blend(index: Int, source: Int, destination: Int, sourceAlpha: Int, destinationAlpha: Int) {
        if (index < 0) {
            GL.glBlendFuncSeparate(source, destination, sourceAlpha, destinationAlpha)
            return
        }
        when (api) {
            Api.CORE -> GLES32.glBlendFuncSeparatei(index, source, destination, sourceAlpha, destinationAlpha)
            Api.EXTENSION -> EXT.glBlendFuncSeparateiEXT(index, source, destination, sourceAlpha, destinationAlpha)
            Api.OES_EXTENSION -> OES.glBlendFuncSeparateiOES(index, source, destination, sourceAlpha, destinationAlpha)
            Api.GLOBAL -> missingIndexed()
        }
    }

    private fun equation(index: Int, color: Int, alpha: Int) {
        if (index < 0) {
            GL.glBlendEquationSeparate(color, alpha)
            return
        }
        when (api) {
            Api.CORE -> GLES32.glBlendEquationSeparatei(index, color, alpha)
            Api.EXTENSION -> EXT.glBlendEquationSeparateiEXT(index, color, alpha)
            Api.OES_EXTENSION -> OES.glBlendEquationSeparateiOES(index, color, alpha)
            Api.GLOBAL -> missingIndexed()
        }
    }

    private companion object {

        val PARAMETERS = intArrayOf(
            GL.GL_BLEND_SRC_RGB, GL.GL_BLEND_DST_RGB, GL.GL_BLEND_SRC_ALPHA, GL.GL_BLEND_DST_ALPHA,
            GL.GL_BLEND_EQUATION_RGB, GL.GL_BLEND_EQUATION_ALPHA,
        )

        fun missingIndexed(): Nothing = error("Indexed draw state is unavailable")
    }
}
