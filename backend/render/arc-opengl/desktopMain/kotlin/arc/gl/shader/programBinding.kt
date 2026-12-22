package arc.gl.shader

import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL20
import org.lwjgl.opengl.GL40

/** Release only this program's native binding. Never act on a recycled or absent handle. */
internal fun unbindProgram(program: Int): Boolean {
    if (program == 0 || GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) != program) return false
    val supportsFeedback = GL.getCapabilities().let { it.OpenGL40 || it.GL_ARB_transform_feedback2 }
    check(!feedbackRunning(supportsFeedback)) { "Pause or finish transform feedback before releasing its current OpenGL program" }
    GL20.glUseProgram(0)
    // Legacy contexts without a feedback-state query may still reject a host-imposed switch.
    check(supportsFeedback || GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) == 0) { "Cannot deactivate the current OpenGL program" }
    return true
}

internal fun feedbackRunning(supported: Boolean): Boolean = supported && GL11.glGetBoolean(GL40.GL_TRANSFORM_FEEDBACK_BUFFER_ACTIVE) &&
        !GL11.glGetBoolean(GL40.GL_TRANSFORM_FEEDBACK_BUFFER_PAUSED)
