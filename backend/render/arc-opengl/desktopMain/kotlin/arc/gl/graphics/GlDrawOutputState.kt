package arc.gl.graphics

import arc.graphics.IndexedDrawOutputs
import org.lwjgl.opengl.ARBDrawBuffersBlend
import org.lwjgl.opengl.GL.getCapabilities
import org.lwjgl.opengl.GL33C as GL
import org.lwjgl.opengl.GL40C
import org.lwjgl.system.MemoryStack

/** Draw buffers can have independent blend/mask state, not just independent attachments. */
internal class GlDrawOutputState(stack: MemoryStack) {

    private val coreBlend = getCapabilities().OpenGL40
    private val state: IndexedDrawOutputs

    init {
        val scratch = stack.mallocInt(4)
        state = IndexedDrawOutputs.capture(
            GL.glGetInteger(GL.GL_MAX_DRAW_BUFFERS), coreBlend || getCapabilities().GL_ARB_draw_buffers_blend,
            enable = { GL.glIsEnabledi(GL.GL_BLEND, it) },
            colorMask = { index ->
                GL.glGetIntegeri_v(GL.GL_COLOR_WRITEMASK, index, scratch)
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
        state.restore(
            enable = { index, enabled ->
                if (index < 0) glToggle(GL.GL_BLEND, enabled)
                else if (enabled) GL.glEnablei(GL.GL_BLEND, index) else GL.glDisablei(GL.GL_BLEND, index)
            },
            colorMask = { index, red, green, blue, alpha ->
                if (index < 0) GL.glColorMask(red, green, blue, alpha) else GL.glColorMaski(index, red, green, blue, alpha)
            },
            blend = { index, source, destination, sourceAlpha, destinationAlpha ->
                when {
                    index < 0 -> GL.glBlendFuncSeparate(source, destination, sourceAlpha, destinationAlpha)
                    coreBlend -> GL40C.glBlendFuncSeparatei(index, source, destination, sourceAlpha, destinationAlpha)
                    else -> ARBDrawBuffersBlend.glBlendFuncSeparateiARB(index, source, destination, sourceAlpha, destinationAlpha)
                }
            },
            equation = { index, color, alpha ->
                when {
                    index < 0 -> GL.glBlendEquationSeparate(color, alpha)
                    coreBlend -> GL40C.glBlendEquationSeparatei(index, color, alpha)
                    else -> ARBDrawBuffersBlend.glBlendEquationSeparateiARB(index, color, alpha)
                }
            },
        )
    }

    private companion object {

        val PARAMETERS = intArrayOf(
            GL.GL_BLEND_SRC_RGB, GL.GL_BLEND_DST_RGB, GL.GL_BLEND_SRC_ALPHA, GL.GL_BLEND_DST_ALPHA,
            GL.GL_BLEND_EQUATION_RGB, GL.GL_BLEND_EQUATION_ALPHA,
        )
    }
}
