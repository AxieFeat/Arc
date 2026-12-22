package arc.gltest

import arc.graphics.Attachment
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

/** A framebuffer blit uses viewport zero, even when the host uses several indexed viewports. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class IndexedScissorTest {

    @Test
    fun resolveDoesNotChangeOtherViewportScissors() = withPbuffer {
        assumeTrue(NativeGl.glGetInteger(NativeGl.GL_MAX_SAMPLES) >= 2)
        val target = AttachmentStore(Attachment(4, 4, depthStencil = false, samples = 2))
        try {
            target.resizeStorage(4, 4, 4)
            NativeGl.glBindFramebuffer(NativeGl.GL_FRAMEBUFFER, target.framebuffer())
            NativeGl.glClear(NativeGl.GL_COLOR_BUFFER_BIT)
            NativeGl.glBindFramebuffer(NativeGl.GL_FRAMEBUFFER, 0)
            NativeGl.glEnablei(NativeGl.GL_SCISSOR_TEST, 0)
            NativeGl.glDisablei(NativeGl.GL_SCISSOR_TEST, 1)

            target.attachment(0)

            assertTrue(NativeGl.glIsEnabledi(NativeGl.GL_SCISSOR_TEST, 0))
            assertFalse(NativeGl.glIsEnabledi(NativeGl.GL_SCISSOR_TEST, 1))
        } finally {
            target.destroyStorage()
        }
    }
}
