package arc.gltest

import arc.graphics.Attachment
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.lwjgl.opengles.GLES.getCapabilities
import org.lwjgl.opengles.GLES30 as GL
import org.lwjgl.opengles.NVViewportArray as NV
import org.lwjgl.opengles.OESViewportArray as OES

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class IndexedResolveScissorTest {

    @Test
    fun leavesOtherViewportsAlone() = withPbuffer {
        val oes = getCapabilities().GL_OES_viewport_array
        assumeTrue(oes || getCapabilities().GL_NV_viewport_array)
        assumeTrue(GL.glGetInteger(GL.GL_MAX_SAMPLES) >= 2 && GL.glGetInteger(OES.GL_MAX_VIEWPORTS_OES) >= 2)
        val target = AttachmentStore(Attachment(4, 4, depthStencil = false, samples = 2))
        try {
            target.resizeStorage(4, 4, 4)
            GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, target.framebuffer())
            GL.glClear(GL.GL_COLOR_BUFFER_BIT)
            GL.glBindFramebuffer(GL.GL_FRAMEBUFFER, 0)
            if (oes) {
                OES.glEnableiOES(GL.GL_SCISSOR_TEST, 0)
                OES.glDisableiOES(GL.GL_SCISSOR_TEST, 1)
            } else {
                NV.glEnableiNV(GL.GL_SCISSOR_TEST, 0)
                NV.glDisableiNV(GL.GL_SCISSOR_TEST, 1)
            }
            target.attachment(0)
            assertTrue(if (oes) OES.glIsEnablediOES(GL.GL_SCISSOR_TEST, 0) else NV.glIsEnablediNV(GL.GL_SCISSOR_TEST, 0))
            assertFalse(if (oes) OES.glIsEnablediOES(GL.GL_SCISSOR_TEST, 1) else NV.glIsEnablediNV(GL.GL_SCISSOR_TEST, 1))
            assertEquals(GL.GL_NO_ERROR, GL.glGetError())
        } finally {
            target.destroyStorage()
        }
    }
}
