package arc.gl.shader

import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL20
import org.lwjgl.opengl.GL40

internal fun supportsFeedbackPause(): Boolean = GL.getCapabilities().let { it.OpenGL40 || it.GL_ARB_transform_feedback2 }

/** A software binding is only a hint: native state can change between Arc calls. */
internal fun selectProgram(program: Int, likelyCurrent: Boolean, supportsFeedback: Boolean) {
    if (likelyCurrent && GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) == program) return
    if (feedbackRunning(supportsFeedback)) {
        // glUseProgram is invalid even for a redundant bind during unpaused feedback.
        // We may adopt a raw host binding only when it actually selects this program.
        check(!likelyCurrent && GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) == program) {
            "Pause or finish transform feedback before switching the current OpenGL program"
        }
        return
    }
    GL20.glUseProgram(program)
    check(supportsFeedback || GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) == program) { "Cannot select the requested OpenGL program" }
}

/** Release only this program's native binding. Never act on a recycled or absent handle. */
internal fun unbindProgram(program: Int, supportsFeedback: Boolean): Boolean {
    if (program == 0 || GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) != program) return false
    check(!feedbackRunning(supportsFeedback)) { "Pause or finish transform feedback before releasing its current OpenGL program" }
    GL20.glUseProgram(0)
    // Legacy contexts without a feedback-state query may still reject a host-imposed switch.
    check(supportsFeedback || GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) == 0) { "Cannot deactivate the current OpenGL program" }
    return true
}

internal fun feedbackRunning(supported: Boolean): Boolean = supported && GL11.glGetBoolean(GL40.GL_TRANSFORM_FEEDBACK_BUFFER_ACTIVE) &&
        !GL11.glGetBoolean(GL40.GL_TRANSFORM_FEEDBACK_BUFFER_PAUSED)
