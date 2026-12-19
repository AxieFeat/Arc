package arc.samples

import arc.Application
import kotlinx.io.files.Path
import java.io.File
import java.util.Properties
import javax.imageio.ImageIO

internal suspend fun Application.runControlFrame(frame: ControlFrame, sample: String, directory: File, report: Properties) {
    val context = renderContext
    frame.withScene(context) { draw ->
        if (sample == "S02") {
            runFrameLoops(draw, report) { frame.capture(this, directory, "manual.png", report) }
        } else {
            context.beginFrame()
            try {
                draw()
            } finally {
                context.endFrame()
            }
        }

        frame.capture(this, directory, "frame.png", report)
    }
}

internal fun ControlFrame.capture(application: Application, directory: File, name: String, report: Properties) {
    application.screenshot(Path(directory.absolutePath), name)

    val image = checkNotNull(ImageIO.read(File(directory, name))) { "Cannot read $name" }
    report["width"] = image.width.toString()
    report["height"] = image.height.toString()

    check(image.width == application.window.width && image.height == application.window.height) {
        "Screenshot size ${image.width} x ${image.height} differs from the framebuffer size"
    }
    check(image.colorModel.hasAlpha()) { "Missing alpha channel in $name" }
    verify(image.width, image.height, image::getRGB)
}
