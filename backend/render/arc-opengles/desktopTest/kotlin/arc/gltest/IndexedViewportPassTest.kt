package arc.gltest

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.lwjgl.opengles.GLES.getCapabilities
import org.lwjgl.opengles.GLES30 as GL
import org.lwjgl.opengles.NVViewportArray as NV
import org.lwjgl.opengles.OESViewportArray as OES

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class IndexedViewportPassTest {

    @Test
    fun restoresAvailableViewports() = withPassContext {
        val oes = getCapabilities().GL_OES_viewport_array
        val nv = getCapabilities().GL_NV_viewport_array
        val indexed = oes || nv
        val last = if (indexed) GL.glGetInteger(OES.GL_MAX_VIEWPORTS_OES) - 1 else 0
        when {
            oes -> {
                OES.glViewportIndexedfOES(last, 0.5f, 0.5f, 4f, 8f)
                OES.glScissorIndexedOES(last, 1, 2, 3, 4)
                OES.glDepthRangeIndexedfOES(last, 0.5f, 1f)
                OES.glEnableiOES(GL.GL_SCISSOR_TEST, last)
            }
            nv -> {
                NV.glViewportIndexedfNV(last, 0.5f, 0.5f, 4f, 8f)
                NV.glScissorIndexedNV(last, 1, 2, 3, 4)
                NV.glDepthRangeIndexedfNV(last, 0.5f, 1f)
                NV.glEnableiNV(GL.GL_SCISSOR_TEST, last)
            }
            else -> {
                GL.glViewport(1, 1, 4, 8)
                GL.glScissor(1, 2, 3, 4)
                GL.glDepthRangef(0.5f, 1f)
                GL.glEnable(GL.GL_SCISSOR_TEST)
            }
        }
        val original = state(last, oes, nv)
        NativeContext.beginScopedPass(emptySet()).use {
            GL.glViewport(0, 0, 8, 8)
            GL.glScissor(0, 0, 8, 8)
            GL.glDepthRangef(0f, 1f)
            GL.glDisable(GL.GL_SCISSOR_TEST)
        }
        assertEquals(original, state(last, oes, nv))
        assertEquals(GL.GL_NO_ERROR, GL.glGetError())
    }

    private fun state(index: Int, oes: Boolean, nv: Boolean): List<Float> = buildList {
        val box = IntArray(4)
        val viewport = FloatArray(4)
        val depth = FloatArray(2)
        val enabled: Boolean
        when {
            oes -> {
                OES.glGetFloati_vOES(GL.GL_VIEWPORT, index, viewport)
                GL.glGetIntegeri_v(GL.GL_SCISSOR_BOX, index, box)
                OES.glGetFloati_vOES(GL.GL_DEPTH_RANGE, index, depth)
                enabled = OES.glIsEnablediOES(GL.GL_SCISSOR_TEST, index)
            }
            nv -> {
                NV.glGetFloati_vNV(GL.GL_VIEWPORT, index, viewport)
                GL.glGetIntegeri_v(GL.GL_SCISSOR_BOX, index, box)
                NV.glGetFloati_vNV(GL.GL_DEPTH_RANGE, index, depth)
                enabled = NV.glIsEnablediNV(GL.GL_SCISSOR_TEST, index)
            }
            else -> {
                GL.glGetFloatv(GL.GL_VIEWPORT, viewport)
                GL.glGetIntegerv(GL.GL_SCISSOR_BOX, box)
                GL.glGetFloatv(GL.GL_DEPTH_RANGE, depth)
                enabled = GL.glIsEnabled(GL.GL_SCISSOR_TEST)
            }
        }
        viewport.forEach { add(it) }
        box.forEach { add(it.toFloat()) }
        depth.forEach { add(it) }
        add(if (enabled) 1f else 0f)
    }
}
