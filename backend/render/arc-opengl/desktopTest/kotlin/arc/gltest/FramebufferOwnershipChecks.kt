package arc.gltest

import arc.graphics.FramebufferAccess
import arc.graphics.RenderContext
import arc.graphics.RenderTarget
import org.lwjgl.opengl.GL11C.glGetInteger
import org.lwjgl.opengl.GL30C.GL_DRAW_FRAMEBUFFER
import org.lwjgl.opengl.GL30C.GL_DRAW_FRAMEBUFFER_BINDING
import org.lwjgl.opengl.GL30C.glBindFramebuffer
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

internal object FramebufferOwnershipChecks {

    private const val TIMEOUT_SECONDS = 5L

    fun verify(context: RenderContext) {
        val access = checkNotNull(context.framebuffer)
        val target = context.createRenderTarget(1, 1)
        target.use {
            context.beginScopedPass().use {
                context.bindTarget(target)
                requireWrongThreadRejected(access, target)
                requireSplitBindingsRejected(access, target)

                // An implementation that merely delegates to a live target still does not own its storage.
                val foreign = object : RenderTarget by target {}
                check(runCatching { access.colorFormat(foreign) }.exceptionOrNull() is IllegalArgumentException)
                check(access.readRgba8(target).isNotEmpty())
            }
        }

        check(runCatching { access.readRgba8(target) }.exceptionOrNull() is IllegalStateException)
    }

    private fun requireWrongThreadRejected(access: FramebufferAccess, target: RenderTarget) {
        val task = FutureTask { runCatching { access.readLinearRgbaWithEvidence(target) }.exceptionOrNull() }
        Thread.ofPlatform().daemon(true).start(task)

        check(task.get(TIMEOUT_SECONDS, TimeUnit.SECONDS) is IllegalStateException)
    }

    private fun requireSplitBindingsRejected(access: FramebufferAccess, target: RenderTarget) {
        val previous = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING)
        glBindFramebuffer(GL_DRAW_FRAMEBUFFER, 0)
        try {
            check(runCatching { access.readRgba8(target) }.exceptionOrNull() is IllegalStateException)
        } finally {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, previous)
        }
    }
}
