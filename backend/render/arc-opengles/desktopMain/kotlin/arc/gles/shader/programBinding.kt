package arc.gles.shader

import org.lwjgl.opengles.GLES
import org.lwjgl.opengles.GLES20
import org.lwjgl.opengles.GLES30

internal fun supportsFeedbackPause(): Boolean = GLES.getCapabilities().GLES30

/** A software binding is only a hint: native state can change between Arc calls. */
internal fun selectProgram(program: Int, likelyCurrent: Boolean, supportsFeedback: Boolean) {
    if (likelyCurrent && GLES20.glGetInteger(GLES20.GL_CURRENT_PROGRAM) == program) return
    if (feedbackRunning(supportsFeedback)) {
        // glUseProgram is invalid even for a redundant bind during unpaused feedback.
        // We may adopt a raw host binding only when it actually selects this program.
        check(!likelyCurrent && GLES20.glGetInteger(GLES20.GL_CURRENT_PROGRAM) == program) {
            "Pause or finish transform feedback before switching the current OpenGL ES program"
        }
        return
    }
    GLES20.glUseProgram(program)
    check(supportsFeedback || GLES20.glGetInteger(GLES20.GL_CURRENT_PROGRAM) == program) { "Cannot select the requested OpenGL ES program" }
}

/** Release only this program's native binding. Never act on a recycled or absent handle. */
internal fun unbindProgram(program: Int, supportsFeedback: Boolean): Boolean {
    if (program == 0 || GLES20.glGetInteger(GLES20.GL_CURRENT_PROGRAM) != program) return false
    check(!feedbackRunning(supportsFeedback)) { "Pause or finish transform feedback before releasing its current OpenGL ES program" }
    GLES20.glUseProgram(0)
    // Legacy contexts without a feedback-state query may still reject a host-imposed switch.
    check(supportsFeedback || GLES20.glGetInteger(GLES20.GL_CURRENT_PROGRAM) == 0) { "Cannot deactivate the current OpenGL ES program" }
    return true
}

internal fun feedbackRunning(supported: Boolean): Boolean = supported && GLES20.glGetBoolean(GLES30.GL_TRANSFORM_FEEDBACK_ACTIVE) &&
        !GLES20.glGetBoolean(GLES30.GL_TRANSFORM_FEEDBACK_PAUSED)
