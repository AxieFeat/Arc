package arc.gltest

import arc.gl.shader.GlUniformTarget

internal typealias FeedbackGl = org.lwjgl.opengl.GL40C

internal const val FEEDBACK_ACTIVE = FeedbackGl.GL_TRANSFORM_FEEDBACK_BUFFER_ACTIVE
internal const val FEEDBACK_PAUSED = FeedbackGl.GL_TRANSFORM_FEEDBACK_BUFFER_PAUSED

internal fun withLegacyUniform(program: Int, write: () -> Unit) {
    GlUniformTarget.BOUND_WITH_FEEDBACK.update(program, { error("Not direct") }, write)
}
