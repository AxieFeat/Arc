package arc.gles.shader

import org.lwjgl.opengles.GLES
import org.lwjgl.opengles.GLES20
import org.lwjgl.opengles.GLES30

/** Release only this program's native binding. Never act on a recycled or absent handle. */
internal fun unbindProgram(program: Int): Boolean {
    if (program == 0 || GLES20.glGetInteger(GLES20.GL_CURRENT_PROGRAM) != program) return false
    val supportsFeedback = GLES.getCapabilities().GLES30
    check(!feedbackRunning(supportsFeedback)) { "Pause or finish transform feedback before releasing its current OpenGL ES program" }
    GLES20.glUseProgram(0)
    // Legacy contexts without a feedback-state query may still reject a host-imposed switch.
    check(supportsFeedback || GLES20.glGetInteger(GLES20.GL_CURRENT_PROGRAM) == 0) { "Cannot deactivate the current OpenGL ES program" }
    return true
}

internal fun feedbackRunning(supported: Boolean): Boolean = supported && GLES20.glGetBoolean(GLES30.GL_TRANSFORM_FEEDBACK_ACTIVE) &&
        !GLES20.glGetBoolean(GLES30.GL_TRANSFORM_FEEDBACK_PAUSED)
