package arc.demo

import arc.Application
import arc.demo.screen.Screen
import arc.demo.shader.ShaderContainer
import arc.input.WindowInputEngine
import arc.window.WindowHandler
import io.github.oshai.kotlinlogging.KotlinLogging

object VoxelGame : WindowHandler {

    val application: Application = Application.find()
    var screen: Screen? = null

    private val logger = KotlinLogging.logger {}

    fun start(input: WindowInputEngine, create: () -> Screen) {
        application.init()
        try {
            val frames = System.getProperty("arc.demo.frames")?.toInt()
            if (frames != null) {
                require(frames > 0) { "Frame count must be positive" }
                application.window.isHidden = true
            }

            try {
                input.hook(application.window)
                loadShaders()

                // Set window handler to this instance.
                application.window.handler = this

                val active = create()
                screen = active

                try {
                    loop(frames)
                } finally {
                    screen = null
                    active.release()
                }
            } finally {
                input.unhook()
            }
        } finally {
            application.close()
        }
    }

    private fun loop(frames: Int?) {
        val renderSystem = application.renderContext

        var remaining = frames
        while (!application.window.shouldClose() && remaining != 0) {
            val window = application.window
            if (!window.metrics.drawable) {
                screen?.pause()
                window.waitEvents()
                continue
            }

            renderSystem.beginFrame()
            try {
                if (!window.metrics.drawable) {
                    screen?.pause()
                    continue
                }

                screen?.render()
            } finally {
                renderSystem.endFrame()
            }
            if (remaining != null) remaining--
        }
    }

    private fun loadShaders() {
        logger.info { "Loading shaders..." }

        val start = System.currentTimeMillis()
        ShaderContainer.positionTexColor

        logger.info { "Shaders loaded in ${System.currentTimeMillis() - start} ms" }
    }
}
