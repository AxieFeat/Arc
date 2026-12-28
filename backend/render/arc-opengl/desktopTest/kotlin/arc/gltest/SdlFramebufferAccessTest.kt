package arc.gltest

import arc.Application
import arc.ArcObjectProvider
import arc.ArcRuntime
import arc.gl.OpenGL
import arc.graphics.FramebufferAccess
import arc.window.SurfaceRequest
import arc.window.Window
import arc.window.WindowDriver
import arc.window.WindowHandler
import arc.window.defaultWindowDriver
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestReporter
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

/**
 * Exercises the stock desktop modules and the actual OpenGL driver without exposing a window.
 */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_SDL_FRAMEBUFFER", matches = "true")
class SdlFramebufferAccessTest {

    @Test
    fun checksTransfersAndOwnership(reporter: TestReporter) {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        ArcRuntime.configure {
            window(HiddenDriver(defaultWindowDriver(SDL)))
            graphics(OpenGL)
        }

        val app = Application.find()
        app.init()
        val previous = try {
            check(app.window.isHidden && app.window.backend.name == SDL)
            val access = checkNotNull(app.renderContext.framebuffer)
            check(app.renderContext.framebuffer === access)
            reporter.publishEntry("graphics", "${app.backend.version}; ${access.vendor}; ${access.renderer}")
            FramebufferChecks.verify(app.renderContext)
            FramebufferOwnershipChecks.verify(app.renderContext)

            access
        } finally {
            app.close()
        }

        requireRetired(previous)
        app.init()
        try {
            val current = checkNotNull(app.renderContext.framebuffer)
            check(current !== previous && current === app.renderContext.framebuffer)
            requireRetired(previous)
            check(current.renderer.isNotBlank())
        } finally {
            app.close()
        }
    }

    private fun requireRetired(access: FramebufferAccess) {
        check(runCatching { access.renderer }.exceptionOrNull() is IllegalStateException)
    }

    private class HiddenDriver(private val driver: WindowDriver) : WindowDriver by driver {

        override fun factory(request: SurfaceRequest): Window.Factory? {
            val selected = driver.factory(request) ?: return null

            return object : Window.Factory {

                override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window =
                    selected.create(name, handler, SIZE, SIZE, false).apply { isHidden = true }
            }
        }
    }

    private companion object {

        const val SDL = "sdl"
        const val SIZE = 64
    }
}
