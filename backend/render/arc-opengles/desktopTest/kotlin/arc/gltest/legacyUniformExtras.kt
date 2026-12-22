package arc.gltest

import arc.gles.shader.GlesUniformTarget

internal typealias FeedbackGl = org.lwjgl.opengles.GLES30

internal const val FEEDBACK_ACTIVE = FeedbackGl.GL_TRANSFORM_FEEDBACK_ACTIVE
internal const val FEEDBACK_PAUSED = FeedbackGl.GL_TRANSFORM_FEEDBACK_PAUSED

internal fun withLegacyUniform(program: Int, write: () -> Unit) {
    GlesUniformTarget.BOUND.update(program, { error("Not core") }, { error("Not extended") }, write)
}
