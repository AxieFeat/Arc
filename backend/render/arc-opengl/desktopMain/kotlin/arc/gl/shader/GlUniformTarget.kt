package arc.gl.shader

import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11
import org.lwjgl.opengl.GL20
import org.lwjgl.opengl.GL40

/** Arc requests OpenGL 4.1; older external contexts may instead expose ARB entry points or require a temporary binding. */
internal enum class GlUniformTarget {

    DIRECT,
    BOUND,
    BOUND_WITH_FEEDBACK;

    inline fun update(program: Int, direct: () -> Unit, bound: () -> Unit) {
        if (this == DIRECT) direct() else withBoundProgram(program, this == BOUND_WITH_FEEDBACK, bound)
    }

    companion object {

        fun current(): GlUniformTarget {
            val capabilities = GL.getCapabilities()
            return when {
                capabilities.OpenGL41 || capabilities.GL_ARB_separate_shader_objects -> DIRECT
                capabilities.OpenGL40 || capabilities.GL_ARB_transform_feedback2 -> BOUND_WITH_FEEDBACK
                else -> BOUND
            }
        }
    }
}

private inline fun withBoundProgram(program: Int, supportsFeedback: Boolean, write: () -> Unit) {
    val previous = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM)
    if (previous == program) {
        write()
        return
    }
    val restorable = previous == 0 || GL20.glGetProgrami(previous, GL20.GL_DELETE_STATUS) == 0 &&
            GL20.glGetProgrami(previous, GL20.GL_LINK_STATUS) != 0
    check(restorable) {
        "The current OpenGL program cannot be restored; switch the host program before updating another shader"
    }
    val resume = supportsFeedback && GL11.glGetBoolean(GL40.GL_TRANSFORM_FEEDBACK_BUFFER_ACTIVE) &&
            !GL11.glGetBoolean(GL40.GL_TRANSFORM_FEEDBACK_BUFFER_PAUSED)
    if (resume) GL40.glPauseTransformFeedback()
    try {
        GL20.glUseProgram(program)
        // Pre-4.0 contexts without transform_feedback2 cannot pause or query active feedback.
        // If a host draw prevents the switch, do not accidentally write into the host program.
        check(supportsFeedback || GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) == program) { "Cannot switch the host's current OpenGL program" }
        try {
            write()
        } finally {
            GL20.glUseProgram(previous)
        }
    } finally {
        if (resume) GL40.glResumeTransformFeedback()
    }
}
