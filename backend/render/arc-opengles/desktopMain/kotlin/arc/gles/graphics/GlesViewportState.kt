package arc.gles.graphics

import org.lwjgl.opengles.GLES.getCapabilities
import org.lwjgl.opengles.GLES30 as GL
import org.lwjgl.opengles.NVViewportArray as NV
import org.lwjgl.opengles.OESViewportArray as OES
import org.lwjgl.system.MemoryStack

/** ES has one viewport unless the current context exposes OES or NV viewport arrays. */
internal class GlesViewportState {

    private val oes = getCapabilities().GL_OES_viewport_array
    private val indexed = oes || getCapabilities().GL_NV_viewport_array
    private val count = if (indexed) GL.glGetInteger(OES.GL_MAX_VIEWPORTS_OES) else 1
    private val viewports = FloatArray(count * 4)
    private val scissors = IntArray(count * 4)
    private val depthRanges = FloatArray(count * 2)
    private val enabled = BooleanArray(count)

    init {
        if (indexed) {
            MemoryStack.stackPush().use { stack ->
                val values = stack.mallocFloat(4)
                val scissor = stack.mallocInt(4)
                for (index in 0 until count) {
                    if (oes) OES.glGetFloati_vOES(GL.GL_VIEWPORT, index, values) else NV.glGetFloati_vNV(GL.GL_VIEWPORT, index, values)
                    values.get(0, viewports, index * 4, 4)
                    if (oes) OES.glGetFloati_vOES(GL.GL_DEPTH_RANGE, index, values) else NV.glGetFloati_vNV(GL.GL_DEPTH_RANGE, index, values)
                    values.get(0, depthRanges, index * 2, 2)
                    GL.glGetIntegeri_v(GL.GL_SCISSOR_BOX, index, scissor)
                    scissor.get(0, scissors, index * 4, 4)
                    enabled[index] = if (oes) OES.glIsEnablediOES(GL.GL_SCISSOR_TEST, index) else NV.glIsEnablediNV(GL.GL_SCISSOR_TEST, index)
                }
            }
        } else {
            GL.glGetFloatv(GL.GL_VIEWPORT, viewports)
            GL.glGetIntegerv(GL.GL_SCISSOR_BOX, scissors)
            GL.glGetFloatv(GL.GL_DEPTH_RANGE, depthRanges)
            enabled[0] = GL.glIsEnabled(GL.GL_SCISSOR_TEST)
        }
    }

    fun restore() {
        when {
            oes -> {
                OES.glViewportArrayvOES(0, viewports)
                OES.glScissorArrayvOES(0, scissors)
                OES.glDepthRangeArrayfvOES(0, depthRanges)
            }
            indexed -> {
                NV.glViewportArrayvNV(0, viewports)
                NV.glScissorArrayvNV(0, scissors)
                NV.glDepthRangeArrayfvNV(0, depthRanges)
            }
            else -> {
                GL.glViewport(viewports[0].toInt(), viewports[1].toInt(), viewports[2].toInt(), viewports[3].toInt())
                GL.glScissor(scissors[0], scissors[1], scissors[2], scissors[3])
                GL.glDepthRangef(depthRanges[0], depthRanges[1])
            }
        }
        if (enabled.all { it == enabled[0] }) {
            glesToggle(GL.GL_SCISSOR_TEST, enabled[0])
        } else {
            enabled.forEachIndexed { index, flag ->
                if (oes) {
                    if (flag) OES.glEnableiOES(GL.GL_SCISSOR_TEST, index) else OES.glDisableiOES(GL.GL_SCISSOR_TEST, index)
                } else {
                    if (flag) NV.glEnableiNV(GL.GL_SCISSOR_TEST, index) else NV.glDisableiNV(GL.GL_SCISSOR_TEST, index)
                }
            }
        }
    }
}
