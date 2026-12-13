package arc.samples

import arc.Application
import arc.ArcSession
import arc.graphics.PngSink
import arc.graphics.RgbaImage
import arc.input.CameraControls
import arc.input.WindowInputEngine
import arc.window.ApplicationSurfaceHost
import kotlinx.io.files.Path
import java.io.File
import java.util.Properties
import kotlin.time.TimeSource

internal suspend fun Application.runCamera(frame: ControlFrame, directory: File, report: Properties, interactive: Boolean) {
    val scene = CameraScene(window.width, window.height)
    report["interactive"] = interactive.toString()

    frame.withScene(renderContext, scene.camera) { draw ->
        if (interactive) {
            runInteractive(scene, draw)
        } else {
            verifyCamera(scene, draw, directory, report)
        }
    }
}

private suspend fun Application.runInteractive(scene: CameraScene, draw: () -> Unit) {
    val clock = TimeSource.Monotonic.markNow()

    WindowInputEngine().use { input ->
        input.hook(window)
        CameraControls(input) { window.isShowCursor = !it }.use { controls ->
            ArcSession.create(ApplicationSurfaceHost(this)).use { session ->
                session.onFrame { frame ->
                    scene.camera.updateAspect(window.width, window.height)
                    scene.step(controls.read(), frame.deltaSeconds.toFloat())
                    draw()
                }
                session.start()

                while (!window.shouldClose()) {
                    session.frame(clock.elapsedNow().inWholeNanoseconds)
                }
            }
        }
    }
}

private fun Application.verifyCamera(scene: CameraScene, draw: () -> Unit, directory: File, report: Properties) {
    val output = Path(directory.absolutePath)
    val initial = renderCamera(draw, output, "initial.png")
    val recording = CameraScenario(scene).record()
    val file = File(directory, "actions.txt")
    file.writeText(CameraRecording.encode(recording))

    val camera = scene.camera
    val position = camera.position
    val direction = camera.ray.direction
    val moved = renderCamera(draw, output, "frame.png")
    check(!initial.pixels.contentEquals(moved.pixels)) { "Camera did not change the rendered frame" }

    val decoded = CameraRecording.decode(file.readText())
    check(decoded == recording)
    scene.replay(decoded)
    check(camera.position == position && camera.ray.direction == direction)

    val replay = renderCamera(draw, output, "replay.png")
    check(moved.pixels.contentEquals(replay.pixels)) { "Replaying the recording changed the frame" }

    report["actions"] = recording.size.toString()
    report["position"] = position.toString()
    report["direction"] = direction.toString()
    report["captured"] = recording.last().actions.captured.toString()
    report["replayMatches"] = "true"
}

private fun Application.renderCamera(draw: () -> Unit, output: Path, name: String): RgbaImage {
    renderContext.beginFrame()
    try {
        draw()
    } finally {
        renderContext.endFrame()
    }

    val image = captureFrame()
    PngSink.write(image, output, name)
    check(image.width == window.width && image.height == window.height)
    val triangle = ControlFrame.TRIANGLE_COLOR or 0xFF000000.toInt()
    check((0 until image.width).any { image.argb(it, image.height / 2) == triangle }) { "Missing triangle in $name" }

    return image
}
