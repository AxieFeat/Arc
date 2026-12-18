package arc.demo

import arc.Application
import arc.audio.SoundEngine
import arc.demo.screen.Screen
import arc.demo.screen.TerrainScreen
import arc.demo.shader.ShaderContainer
import arc.input.WindowInputEngine
import arc.window.WindowHandler
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlin.system.exitProcess

object VoxelGame : WindowHandler {

    val application: Application = Application.find()
    private val soundEngine: SoundEngine = SoundEngine.find()
    var screen: Screen? = null

    private val logger = KotlinLogging.logger {}

    fun start(input: WindowInputEngine) {
        application.init()
        try {
            val frames = System.getProperty("arc.demo.frames")?.toInt()
            if (frames != null) {
                require(frames > 0) { "Frame count must be positive" }
                application.window.isHidden = true
            }

            soundEngine.start()
            try {
                input.hook(application.window)
                loadShaders()

                // Set window handler to this instance.
                application.window.handler = this

                screen = TerrainScreen

//                val asset = classpath("arc/sound/pigstep.ogg").asFileAsset()
//                val sound = SoundLoader.of(SoundFormat.OGG).load(asset)
//
//                sound.play(volume = 0.3f, loop = true)

                try {
                    if (java.lang.Boolean.getBoolean("arc.demo.boundary")) TerrainScreen.verifyBoundary()
                    loop(frames)
                } finally {
                    TerrainScreen.release()
                }
            } finally {
                input.unhook()
                soundEngine.stop()
            }
        } finally {
            application.close()
        }

        exitProcess(0)
    }

    private fun loop(frames: Int?) {
        val renderSystem = application.renderContext

        var remaining = frames
        while (!application.window.shouldClose() && remaining != 0) {
            val window = application.window
            if (!window.metrics.drawable) {
                window.waitEvents()
                continue
            }

            renderSystem.beginFrame()
            try {
                if (window.metrics.drawable) {
                    screen?.render() // Render our scene.
                }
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
