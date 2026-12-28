package arc.gltest

import arc.ArcObjectProvider
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

/**
 * Runs the framebuffer contract in a private desktop context.
 */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class FramebufferAccessTest {

    @Test
    fun verifiesBoundTargets() {
        withPbuffer {
            ArcObjectProvider.install()
            ArcObjectProvider.bootstrap()
            try {
                FramebufferChecks.verify(NativeContext)
            } finally {
                NativeContext.releaseDevice()
            }
        }
    }
}
