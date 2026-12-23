package arc.gltest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.lwjgl.opengl.GL.getCapabilities
import org.lwjgl.opengl.GL41C as GL

/** Even an empty pass must not broadcast viewport zero over the host's other viewports. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class IndexedViewportPassTest {

    @ParameterizedTest
    @ValueSource(booleans = [false, true])
    fun preservesAllViewports(mutate: Boolean) = withPassContext {
        val indexed = getCapabilities().let { it.OpenGL41 || it.GL_ARB_viewport_array }
        val indices = if (indexed) {
            val last = GL.glGetInteger(GL.GL_MAX_VIEWPORTS) - 1
            intArrayOf(0, 1, last).also { slots ->
                slots.forEachIndexed { ordinal, index ->
                    GL.glViewportIndexedf(index, ordinal + 0.5f, ordinal + QUARTER.toFloat(), 4f, 8f)
                    GL.glScissorIndexed(index, ordinal + 1, ordinal, 3, 4)
                    GL.glDepthRangeIndexed(index, ordinal * QUARTER, 1.0 - ordinal * QUARTER)
                    if (ordinal == 1) GL.glEnablei(GL.GL_SCISSOR_TEST, index) else GL.glDisablei(GL.GL_SCISSOR_TEST, index)
                }
            }
        } else {
            GL.glViewport(1, 2, 4, 8)
            GL.glScissor(1, 2, 3, 4)
            GL.glDepthRange(QUARTER, 1.0)
            GL.glDisable(GL.GL_SCISSOR_TEST)
            intArrayOf(0)
        }
        val original = indices.map { viewport(it, indexed) }
        NativeContext.beginScopedPass(emptySet()).use {
            if (mutate) {
                GL.glViewport(0, 0, 8, 8)
                GL.glScissor(0, 0, 8, 8)
                GL.glDepthRange(0.0, 1.0)
                GL.glEnable(GL.GL_SCISSOR_TEST)
            }
        }
        assertEquals(original, indices.map { viewport(it, indexed) })
        assertEquals(GL.GL_NO_ERROR, GL.glGetError())
    }

    private fun viewport(index: Int, indexed: Boolean): List<Double> = buildList {
        val rectangle = FloatArray(4)
        val box = IntArray(4)
        val depth = DoubleArray(2)
        if (indexed) {
            GL.glGetFloati_v(GL.GL_VIEWPORT, index, rectangle)
            GL.glGetIntegeri_v(GL.GL_SCISSOR_BOX, index, box)
            GL.glGetDoublei_v(GL.GL_DEPTH_RANGE, index, depth)
        } else {
            GL.glGetFloatv(GL.GL_VIEWPORT, rectangle)
            GL.glGetIntegerv(GL.GL_SCISSOR_BOX, box)
            GL.glGetDoublev(GL.GL_DEPTH_RANGE, depth)
        }
        rectangle.forEach { add(it.toDouble()) }
        box.forEach { add(it.toDouble()) }
        depth.forEach { add(it) }
        val enabled = if (indexed) GL.glIsEnabledi(GL.GL_SCISSOR_TEST, index) else GL.glIsEnabled(GL.GL_SCISSOR_TEST)
        add(if (enabled) 1.0 else 0.0)
    }

    private companion object {

        const val QUARTER = 0.25
    }
}
