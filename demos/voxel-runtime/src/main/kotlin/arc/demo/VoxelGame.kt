package arc.demo

import arc.Application
import arc.demo.screen.Screen
import arc.demo.shader.ShaderContainer
import arc.graphics.RgbaImage
import arc.input.WindowInputEngine
import kotlin.time.TimeSource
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

            val probe = java.lang.Boolean.getBoolean("arc.demo.controls")
            when {
                probe -> application.window.resize(1019, 637)
                frames == null -> application.window.resize(1280, 760)
                else -> application.window.resize(1024, 640)
            }
            try {
                input.hook(application.window)
                loadShaders()

                // Set window handler to this instance.
                application.window.handler = this

                val active = create()
                screen = active

                try {
                    val embedded = System.getProperty("arc.application") == "opengles"
                    ScenePanel(application, embedded).use { panel ->
                        active.settings(panel)
                        loop(frames, panel, embedded)
                    }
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

    private fun loop(frames: Int?, panel: ScenePanel, embedded: Boolean) {
        val start = TimeSource.Monotonic.markNow()
        val folder = System.getProperty("arc.demo.capture")
        val renderSystem = application.renderContext

        var remaining = frames
        while (!application.window.shouldClose() && remaining != 0) {
            val window = application.window
            if (!window.metrics.drawable) {
                window.waitEvents()
                continue
            }

            val capture = remaining == 1 && folder != null
            var image: RgbaImage? = null
            renderSystem.beginFrame()
            try {
                if (window.metrics.drawable) {
                    val time = start.elapsedNow().inWholeMilliseconds / 1000f
                    panel.begin(time)
                    panel.output.render { screen?.render() }
                    panel.draw(time)
                    if (capture && embedded) image = application.captureFrame()
                }
            } finally {
                renderSystem.endFrame()
            }

            if (capture) saveFrame(image ?: application.captureFrame(), checkNotNull(folder))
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
