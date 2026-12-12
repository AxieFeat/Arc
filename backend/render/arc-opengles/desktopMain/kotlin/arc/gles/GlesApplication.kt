package arc.gles

import arc.AbstractApplication
import arc.Application
import arc.ApplicationBackend
import arc.gles.graphics.GlesRenderContext
import arc.window.EmptyWindowHandler
import arc.window.egl.EglGlesWindow
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.opengles.GLES
import org.lwjgl.opengles.GLES20.GL_BACK
import org.lwjgl.opengles.GLES20.GL_RGBA
import org.lwjgl.opengles.GLES20.GL_UNSIGNED_BYTE
import org.lwjgl.opengles.GLES20.glReadPixels
import org.lwjgl.opengles.GLES30.glReadBuffer
import org.lwjgl.system.MemoryUtil
import kotlinx.io.files.Path

internal object GlesApplication : AbstractApplication() {

    override val logger: KLogger = KotlinLogging.logger {}

    override val backend: ApplicationBackend = GlesApplicationBackend

    private var _window: EglGlesWindow? = null
    private var _renderSystem: GlesRenderContext? = null

    override val window: EglGlesWindow
        get() = checkNotNull(_window) {
            "Window is not initialized yet. Accessing it before Application.init() is not allowed."
        }
    override val renderContext: GlesRenderContext
        get() = checkNotNull(_renderSystem) {
            "RenderSystem is not initialized yet. Accessing it before Application.init() is not allowed."
        }

    override fun init() {
        super.init()

        _window = EglGlesWindow(
            name = "",
            handler = EmptyWindowHandler,
            width = 720,
            height = 420,
            isResizable = true,
        )

        _renderSystem = GlesRenderContext

        window.create()

        GLES.createCapabilities()

        printStartedMessage()
    }

    override fun screenshot(folder: Path, name: String) {
        val width = window.width
        val height = window.height
        val buffer = MemoryUtil.memAlloc(Math.multiplyExact(Math.multiplyExact(width, height), 4))
        try {
            glReadBuffer(GL_BACK)
            glReadPixels(0, 0, width, height, GL_RGBA, GL_UNSIGNED_BYTE, buffer)
            saveScreenshot(folder, name, width, height, buffer)
        } finally {
            MemoryUtil.memFree(buffer)
        }
    }

    override fun close() {
        try {
            window.close()
        } finally {
            GLES.setCapabilities(null)
        }
    }

    internal object Provider : Application.Provider {

        override fun provide(): Application {
            return GlesApplication
        }
    }
}
