package arc.gl

import arc.AbstractApplication
import arc.Application
import arc.ApplicationBackend
import arc.gl.graphics.GlRenderContext
import arc.gl.window.GlfwGlWindow
import arc.graphics.RenderContext
import arc.window.EmptyWindowHandler
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11.GL_FRONT
import org.lwjgl.opengl.GL11.GL_RGBA
import org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE
import org.lwjgl.opengl.GL11.glReadBuffer
import org.lwjgl.opengl.GL11.glReadPixels
import org.lwjgl.system.MemoryUtil
import kotlinx.io.files.Path

internal object GlApplication : AbstractApplication() {

    override val logger: KLogger = KotlinLogging.logger {}

    override val backend: ApplicationBackend = GlApplicationBackend

    private var _window: GlfwGlWindow? = null
    private var _renderSystem: GlRenderContext? = null

    override val window: GlfwGlWindow
        get() = checkNotNull(_window) {
            "Window is not initialized yet. Accessing it before Application.init() is not allowed."
        }
    override val renderContext: RenderContext
        get() = checkNotNull(_renderSystem) {
            "RenderSystem is not initialized yet. Accessing it before Application.init() is not allowed."
        }

    override fun init() {
        super.init()
        _window = GlfwGlWindow(
            name = "",
            handler = EmptyWindowHandler,
            width = 720,
            height = 420,
            isResizable = true
        )

        _renderSystem = GlRenderContext

        window.create()

        GL.createCapabilities()

        printStartedMessage()
    }

    override fun screenshot(folder: Path, name: String) {
        val width = window.width
        val height = window.height
        val buffer = MemoryUtil.memAlloc(Math.multiplyExact(Math.multiplyExact(width, height), 4))
        try {
            glReadBuffer(GL_FRONT)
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
            GL.setCapabilities(null)
        }
    }

    internal object Provider : Application.Provider {

        override fun provide(): Application {
            return GlApplication
        }
    }
}
