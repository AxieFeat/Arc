package arc.samples

import arc.Application
import arc.ArcSession
import arc.graphics.PngSink
import kotlinx.io.files.Path
import java.util.Properties
import kotlin.time.TimeSource

internal class Captures(
    private val application: Application,
    private val frame: ControlFrame,
    private val directory: Path,
    private val report: Properties
) {

    private val clock = TimeSource.Monotonic.markNow()
    var surface = 0L
    var delta = 0.0

    fun tick(session: ArcSession) {
        session.frame(clock.elapsedNow().inWholeNanoseconds)
    }

    fun render(session: ArcSession, name: String) {
        val previous = surface
        tick(session)
        check(surface > previous) { "No new drawable for $name" }

        val image = application.captureFrame()
        check(image.width == application.window.width && image.height == application.window.height)
        val reference = frame.reference(image.width, image.height)
        val diff = reference.compareFrame(image)
        PngSink.write(reference, directory, "$name-reference.png")
        PngSink.write(image, directory, "$name.png")
        PngSink.write(diff.image, directory, "$name-diff.png")

        report["$name.surface"] = surface.toString()
        report["$name.device"] = application.renderContext.resourceGeneration.toString()
        report["$name.size"] = "${image.width}x${image.height}"
        report["$name.mismatches"] = diff.mismatches.toString()

        frame.verify(image.width, image.height, image::argb)
        check(diff.mismatches == 0) { "$name differs from the reference at ${diff.mismatches} pixels" }
    }
}
