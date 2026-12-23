package arc.samples

import arc.Application
import arc.d3d.Direct3DContext
import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import arc.graphics.PngSink
import kotlinx.io.files.Path
import java.io.File
import java.util.Properties

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun Application.runDirectCube(directory: File, report: Properties) {
    val context = renderContext
    val original = window.metrics
    val output = Path(directory.absolutePath)
    val hashes = mutableMapOf<String, ByteArray>()

    record(report, output, hashes, "initial")
    window.isVsync = false
    window.resize(original.logicalWidth * 3 / 4, original.logicalHeight * 3 / 4)
    window.pollEvents()
    check(window.width != original.framebufferWidth)
    record(report, output, hashes, "resized")
    check(context.surfaceGeneration >= 2)

    window.resize(original.logicalWidth, original.logicalHeight)
    window.pollEvents()
    window.isVsync = true
    if (context is Direct3DContext) {
        verifySubmissions(report)
        val stale = context.device.createBuffer(BufferDescription(16, setOf(BufferUsage.VERTEX)))
        context.recreateDevice()
        check(context.resourceGeneration != renderContext.resourceGeneration)
        check(runCatching { stale.isReady }.exceptionOrNull() is IllegalStateException)
        stale.close()
        report["oldBufferRejected"] = "true"
    }
    record(report, output, hashes, "reopened")
    report["restoredFrames"] = hashes.size.toString()
}

private fun Application.record(report: Properties, output: Path, hashes: MutableMap<String, ByteArray>, stage: String) {
    GeometrySample(this, false) { name, image ->
        check(image.width == window.width && image.height == window.height)
        if (stage == "initial") hashes[name] = image.pixels
        if (stage == "reopened") check(hashes.getValue(name).contentEquals(image.pixels))
        PngSink.write(image, output, "$stage-$name.png")
    }.use { scene ->
        val graphics = scene.context
        if (graphics is Direct3DContext) {
            val shader = scene.own(graphics.program(GeometrySample::class.java, "/direct/cube", mapOf("angle" to 0, "aspect" to 1)))
            shader.compileShaders()
            scene.indexedCube(shader)
        } else {
            scene.indexedCube()
        }
        report.putAll(scene.report)
    }
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private fun Application.verifySubmissions(report: Properties) {
    val context = renderContext
    val device = context.device
    val source = BufferDescription(16, setOf(BufferUsage.VERTEX, BufferUsage.TRANSFER_SOURCE), MemoryUsage.DYNAMIC)
    val audit = BufferDescription(128, setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK)
    device.createBuffer(audit).use { output ->
        device.createBuffer(source).use { buffer ->
            repeat(8) { i ->
                context.beginFrame()
                try {
                    context.clearTarget(i / 7f, 0f, 0f, 1f)
                    packed(16) { data ->
                        repeat(4) { data[it * 4] = i * 4 + it }
                        buffer.write(data)
                    }
                    buffer.copyTo(output, 16, destinationOffset = i * 16L)
                } finally {
                    context.endFrame()
                }
            }
        }
        val bytes = output.read()
        repeat(32) { check(bytes.intAt(it * 4) == it) }
        check(output.isReady && captureFrame().argb(0, 0) == 0xffff0000.toInt())
        report["submissionsBeforeRead"] = "8"
    }
}
