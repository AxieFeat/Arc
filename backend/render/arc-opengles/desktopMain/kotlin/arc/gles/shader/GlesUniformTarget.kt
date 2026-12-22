package arc.gles.shader

import org.lwjgl.opengles.GLES
import org.lwjgl.opengles.GLES20
import org.lwjgl.opengles.GLES30

/** Resolve the available program-uniform entry points once per owning context. */
internal enum class GlesUniformTarget {

    CORE,
    EXTENSION,
    BOUND,
    BOUND_ES2;

    inline fun update(program: Int, direct: () -> Unit, extension: () -> Unit, bound: () -> Unit) {
        when (this) {
            CORE -> direct()
            EXTENSION -> extension()
            BOUND, BOUND_ES2 -> withBoundProgram(program, this == BOUND, bound)
        }
    }

    companion object {

        fun current(): GlesUniformTarget {
            val capabilities = GLES.getCapabilities()
            return when {
                capabilities.GLES31 -> CORE
                capabilities.GL_EXT_separate_shader_objects -> EXTENSION
                capabilities.GLES30 -> BOUND
                else -> BOUND_ES2
            }
        }
    }
}

private inline fun withBoundProgram(program: Int, supportsFeedback: Boolean, write: () -> Unit) {
    val previous = GLES20.glGetInteger(GLES20.GL_CURRENT_PROGRAM)
    if (previous == program) {
        write()
        return
    }
    // Unbinding a delete-pending program would destroy it. A failed relink can also leave a
    // running executable that cannot be rebound. Never invalidate the host to update another shader.
    val restorable = previous == 0 || GLES20.glGetProgrami(previous, GLES20.GL_DELETE_STATUS) == 0 &&
            GLES20.glGetProgrami(previous, GLES20.GL_LINK_STATUS) != 0
    check(restorable) {
        "The current OpenGL ES program cannot be restored; switch the host program before updating another shader"
    }
    val resume = supportsFeedback && GLES20.glGetBoolean(GLES30.GL_TRANSFORM_FEEDBACK_ACTIVE) &&
            !GLES20.glGetBoolean(GLES30.GL_TRANSFORM_FEEDBACK_PAUSED)
    if (resume) GLES30.glPauseTransformFeedback()
    try {
        GLES20.glUseProgram(program)
        check(supportsFeedback || GLES20.glGetInteger(GLES20.GL_CURRENT_PROGRAM) == program) { "Cannot switch the host's current OpenGL ES program" }
        try {
            write()
        } finally {
            GLES20.glUseProgram(previous)
        }
    } finally {
        if (resume) GLES30.glResumeTransformFeedback()
    }
}
