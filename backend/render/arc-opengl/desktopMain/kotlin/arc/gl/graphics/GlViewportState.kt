package arc.gl.graphics

import org.lwjgl.opengl.GL.getCapabilities
import org.lwjgl.opengl.GL33C as GL
import org.lwjgl.opengl.GL41C
import org.lwjgl.system.MemoryStack

/** Viewport rectangles, depth ranges and scissor enable/box are independently indexed on GL 4.1. */
internal class GlViewportState(stack: MemoryStack) {

    private val indexed = getCapabilities().let { it.OpenGL41 || it.GL_ARB_viewport_array }
    private val count = if (indexed) GL.glGetInteger(GL41C.GL_MAX_VIEWPORTS) else 1
    private val viewports = FloatArray(count * 4)
    private val scissors = IntArray(count * 4)
    private val depthRanges = DoubleArray(count * 2)
    private val enabled = BooleanArray(count)

    init {
        if (indexed) {
            val viewport = stack.mallocFloat(4)
            val scissor = stack.mallocInt(4)
            val depth = stack.mallocDouble(2)
            for (index in 0 until count) {
                GL41C.glGetFloati_v(GL.GL_VIEWPORT, index, viewport)
                GL.glGetIntegeri_v(GL.GL_SCISSOR_BOX, index, scissor)
                GL41C.glGetDoublei_v(GL.GL_DEPTH_RANGE, index, depth)
                viewport.get(0, viewports, index * 4, 4)
                scissor.get(0, scissors, index * 4, 4)
                depth.get(0, depthRanges, index * 2, 2)
                enabled[index] = GL.glIsEnabledi(GL.GL_SCISSOR_TEST, index)
            }
        } else {
            GL.glGetFloatv(GL.GL_VIEWPORT, viewports)
            GL.glGetIntegerv(GL.GL_SCISSOR_BOX, scissors)
            GL.glGetDoublev(GL.GL_DEPTH_RANGE, depthRanges)
            enabled[0] = GL.glIsEnabled(GL.GL_SCISSOR_TEST)
        }
    }

    fun restore() {
        if (indexed) {
            GL41C.glViewportArrayv(0, viewports)
            GL41C.glScissorArrayv(0, scissors)
            GL41C.glDepthRangeArrayv(0, depthRanges)
            restoreGlEnables(GL.GL_SCISSOR_TEST, enabled)
        } else {
            GL.glViewport(viewports[0].toInt(), viewports[1].toInt(), viewports[2].toInt(), viewports[3].toInt())
            GL.glScissor(scissors[0], scissors[1], scissors[2], scissors[3])
            GL.glDepthRange(depthRanges[0], depthRanges[1])
            glToggle(GL.GL_SCISSOR_TEST, enabled[0])
        }
    }
}

/** A broadcast is safe only when all of the caller's indexed enables were identical. */
internal fun restoreGlEnables(capability: Int, enabled: BooleanArray) {
    val first = enabled[0]
    if (enabled.all { it == first }) {
        glToggle(capability, first)
    } else {
        enabled.forEachIndexed { index, flag ->
            if (flag) GL.glEnablei(capability, index) else GL.glDisablei(capability, index)
        }
    }
}
