package arc.gltest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.lwjgl.opengles.EXTDrawBuffersIndexed as EXT
import org.lwjgl.opengles.GLES.getCapabilities
import org.lwjgl.opengles.GLES30 as GL
import org.lwjgl.opengles.GLES32
import org.lwjgl.opengles.OESDrawBuffersIndexed as OES

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class IndexedBlendPassTest {

    @Test
    fun preservesAvailableDrawState() = withPassContext {
        val caps = getCapabilities()
        val last = GL.glGetInteger(GL.GL_MAX_DRAW_BUFFERS) - 1
        val enabled: () -> Boolean
        val indexed = caps.GLES32 || caps.GL_EXT_draw_buffers_indexed || caps.GL_OES_draw_buffers_indexed
        when {
            caps.GLES32 -> {
                GLES32.glEnablei(GL.GL_BLEND, last)
                GLES32.glColorMaski(last, true, false, false, false)
                GLES32.glBlendFuncSeparatei(last, GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA, GL.GL_ZERO, GL.GL_ONE)
                GLES32.glBlendEquationSeparatei(last, GL.GL_FUNC_REVERSE_SUBTRACT, GL.GL_MAX)
                enabled = { GLES32.glIsEnabledi(GL.GL_BLEND, last) }
            }
            caps.GL_EXT_draw_buffers_indexed -> {
                EXT.glEnableiEXT(GL.GL_BLEND, last)
                EXT.glColorMaskiEXT(last, true, false, false, false)
                EXT.glBlendFuncSeparateiEXT(last, GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA, GL.GL_ZERO, GL.GL_ONE)
                EXT.glBlendEquationSeparateiEXT(last, GL.GL_FUNC_REVERSE_SUBTRACT, GL.GL_MAX)
                enabled = { EXT.glIsEnablediEXT(GL.GL_BLEND, last) }
            }
            caps.GL_OES_draw_buffers_indexed -> {
                OES.glEnableiOES(GL.GL_BLEND, last)
                OES.glColorMaskiOES(last, true, false, false, false)
                OES.glBlendFuncSeparateiOES(last, GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA, GL.GL_ZERO, GL.GL_ONE)
                OES.glBlendEquationSeparateiOES(last, GL.GL_FUNC_REVERSE_SUBTRACT, GL.GL_MAX)
                enabled = { OES.glIsEnablediOES(GL.GL_BLEND, last) }
            }
            else -> {
                GL.glEnable(GL.GL_BLEND)
                GL.glColorMask(true, false, false, false)
                GL.glBlendFuncSeparate(GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA, GL.GL_ZERO, GL.GL_ONE)
                GL.glBlendEquationSeparate(GL.GL_FUNC_REVERSE_SUBTRACT, GL.GL_MAX)
                enabled = { GL.glIsEnabled(GL.GL_BLEND) }
            }
        }
        val original = output(last, indexed)
        NativeContext.beginScopedPass(emptySet()).use {
            GL.glDisable(GL.GL_BLEND)
            GL.glColorMask(false, true, false, true)
            GL.glBlendFunc(GL.GL_ONE, GL.GL_ZERO)
            GL.glBlendEquation(GL.GL_FUNC_ADD)
        }
        assertEquals(true, enabled())
        assertEquals(original, output(last, indexed))
        assertEquals(GL.GL_NO_ERROR, GL.glGetError())
    }

    private fun output(index: Int, indexed: Boolean): List<Int> = buildList {
        val mask = IntArray(4)
        if (indexed) GL.glGetIntegeri_v(GL.GL_COLOR_WRITEMASK, index, mask) else GL.glGetIntegerv(GL.GL_COLOR_WRITEMASK, mask)
        mask.forEach { add(it) }
        for (parameter in intArrayOf(
            GL.GL_BLEND_SRC_RGB, GL.GL_BLEND_DST_RGB, GL.GL_BLEND_SRC_ALPHA, GL.GL_BLEND_DST_ALPHA,
            GL.GL_BLEND_EQUATION_RGB, GL.GL_BLEND_EQUATION_ALPHA,
        )) {
            add(if (indexed) GL.glGetIntegeri(parameter, index) else GL.glGetInteger(parameter))
        }
    }
}
