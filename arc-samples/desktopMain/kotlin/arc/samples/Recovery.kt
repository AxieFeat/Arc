package arc.samples

import arc.Application
import arc.ArcSession
import arc.asset.AssetSource
import arc.asset.ClasspathAssetSource
import arc.graphics.DeviceResource
import arc.graphics.PngSink
import arc.texture.NativeImageDecoder
import arc.window.ApplicationSurfaceHost
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.io.files.Path
import java.io.File
import java.util.Properties
import kotlin.time.TimeSource

internal suspend fun Application.runRecovery(frame: ControlFrame, directory: File, report: Properties) {
    val host = ApplicationSurfaceHost(this)
    val source = ClasspathAssetSource()
    ArcSession.create(host).use { session ->
        session.loadResource({ frame.loadScene(source, NativeImageDecoder) }) { descriptor ->
            DeviceResource(descriptor).use { scene ->
                val captures = Captures(this, frame, Path(directory.absolutePath), report)
                verifyRecovery(host, session, scene, captures, report)
            }
        }

        verifyLateLoad(session, report)
    }
}

private fun Application.verifyRecovery(
    host: ApplicationSurfaceHost,
    session: ArcSession,
    scene: DeviceResource<ControlScene>,
    captures: Captures,
    report: Properties
) {
    val original = window.metrics
    val first = scene.get(renderContext).vertices
    val device = renderContext.resourceGeneration
    var replacements = 0

    session.onDeviceChanged { previous, current ->
        check(previous == device && current != device)
        // Check the backend before the resource holder discards the old wrappers.
        val failure = runCatching { first.bind() }.exceptionOrNull()
        check(failure is IllegalStateException) { "The old vertex buffer was accepted after device replacement" }
        report["oldBufferRejected"] = "true"
        replacements++
    }
    session.onFrame { frame ->
        check(frame.deviceGeneration == renderContext.resourceGeneration)
        check(frame.width == window.width && frame.height == window.height)
        scene.get(renderContext).draw()
        captures.surface = frame.surfaceGeneration
        captures.delta = frame.deltaSeconds
    }
    session.start()
    captures.render(session, "initial")

    window.resize(original.logicalWidth * 3 / 4, original.logicalHeight * 3 / 4)
    captures.render(session, "resized")
    check(window.width != original.framebufferWidth && window.height != original.framebufferHeight)
    check(scene.get(renderContext).vertices === first)

    window.resize(original.logicalWidth, original.logicalHeight)
    captures.render(session, "restored")
    check(window.width == original.framebufferWidth && window.height == original.framebufferHeight)

    // Drop the surface independently of resize. The next drawable has exactly the same dimensions.
    val generation = renderContext.surfaceGeneration
    val drawn = session.completedFrames
    host.detachSurface()
    captures.tick(session)
    check(session.completedFrames == drawn && !host.isAvailable)
    host.attachSurface()
    captures.render(session, "surface")
    check(captures.delta == 0.0 && session.completedFrames == drawn + 1)
    check(window.width == original.framebufferWidth && window.height == original.framebufferHeight)
    if (generation != 0L) check(renderContext.surfaceGeneration > generation)
    check(renderContext.resourceGeneration == device && scene.get(renderContext).vertices === first)
    report["surfaceResumeDelta"] = captures.delta.toString()
    report["skippedFrames"] = "1"
    report["geometryPreserved"] = "true"

    session.pause()
    close()
    init()
    window.isHidden = true
    session.resume()

    captures.render(session, "frame")
    check(replacements == 1 && scene.get(renderContext).vertices !== first)
    report["deviceReplacements"] = replacements.toString()
}

private class Captures(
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

private suspend fun Application.verifyLateLoad(session: ArcSession, report: Properties) = coroutineScope {
    val started = CompletableDeferred<Unit>()
    val bytes = CompletableDeferred<ByteArray>()
    val delayed = AssetSource {
        started.complete(Unit)
        bytes.await()
    }

    var uploads = 0
    val request = launch {
        session.loadResource({ delayed.read("pending") }) {
            uploads++
            renderContext.createRgbaTexture(1, 1, it).close()
        }
    }
    started.await()
    session.close()
    this@verifyLateLoad.close()
    bytes.complete(ByteArray(4))
    request.join()

    check(request.isCancelled && uploads == 0) { "A pending upload survived session shutdown" }
    report["lateUploads"] = uploads.toString()
}
