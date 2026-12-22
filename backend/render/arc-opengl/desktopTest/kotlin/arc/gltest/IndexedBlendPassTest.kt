package arc.gltest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.lwjgl.opengl.ARBDrawBuffersBlend
import org.lwjgl.opengl.GL.getCapabilities
import org.lwjgl.opengl.GL40C as GL

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class IndexedBlendPassTest {

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun preservesAllDrawOutputs(mutate: Boolean) = withPassContext {
        val core = getCapabilities().OpenGL40
        val indexed = core || getCapabilities().GL_ARB_draw_buffers_blend
        val last = GL.glGetInteger(GL.GL_MAX_DRAW_BUFFERS) - 1
        val indices = intArrayOf(0, 1, last)
        GL.glDisable(GL.GL_BLEND)
        GL.glEnablei(GL.GL_BLEND, 1)
        GL.glColorMaski(0, true, false, false, true)
        GL.glColorMaski(last, false, true, true, false)
        when {
            core -> {
                GL.glBlendFuncSeparatei(1, GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA, GL.GL_ZERO, GL.GL_ONE)
                GL.glBlendEquationSeparatei(last, GL.GL_FUNC_REVERSE_SUBTRACT, GL.GL_MAX)
            }
            indexed -> {
                ARBDrawBuffersBlend.glBlendFuncSeparateiARB(1, GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA, GL.GL_ZERO, GL.GL_ONE)
                ARBDrawBuffersBlend.glBlendEquationSeparateiARB(last, GL.GL_FUNC_REVERSE_SUBTRACT, GL.GL_MAX)
            }
            else -> {
                GL.glBlendFuncSeparate(GL.GL_SRC_ALPHA, GL.GL_ONE_MINUS_SRC_ALPHA, GL.GL_ZERO, GL.GL_ONE)
                GL.glBlendEquationSeparate(GL.GL_FUNC_REVERSE_SUBTRACT, GL.GL_MAX)
            }
        }
        val original = indices.map { output(it, indexed) }
        NativeContext.beginScopedPass(emptySet()).use {
            if (mutate) {
                GL.glEnable(GL.GL_BLEND)
                GL.glColorMask(false, false, false, false)
                GL.glBlendFunc(GL.GL_ONE, GL.GL_ZERO)
                GL.glBlendEquation(GL.GL_FUNC_SUBTRACT)
            }
        }
        assertEquals(original, indices.map { output(it, indexed) })
        assertEquals(GL.GL_NO_ERROR, GL.glGetError())
    }

    private fun output(index: Int, indexed: Boolean): List<Int> = buildList {
        val mask = IntArray(4)
        GL.glGetIntegeri_v(GL.GL_COLOR_WRITEMASK, index, mask)
        mask.forEach { add(it) }
        add(if (GL.glIsEnabledi(GL.GL_BLEND, index)) 1 else 0)
        for (parameter in intArrayOf(
            GL.GL_BLEND_SRC_RGB, GL.GL_BLEND_DST_RGB, GL.GL_BLEND_SRC_ALPHA, GL.GL_BLEND_DST_ALPHA,
            GL.GL_BLEND_EQUATION_RGB, GL.GL_BLEND_EQUATION_ALPHA,
        )) {
            add(if (indexed) GL.glGetIntegeri(parameter, index) else GL.glGetInteger(parameter))
        }
    }
}
