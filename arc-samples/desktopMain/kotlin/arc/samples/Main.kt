package arc.samples

import arc.Application
import arc.gl.OpenGL
import arc.graphics.PngSink
import arc.vk.Vulkan
import arc.vk.VulkanUnavailableException
import kotlinx.coroutines.runBlocking
import kotlinx.io.files.Path
import java.io.File
import java.nio.file.Files
import java.util.Properties
import javax.imageio.ImageIO

private const val OPENGL = "opengl"
private const val VULKAN = "vulkan"
private const val STATUS = "status"
private const val REASON = "reason"

// Resume suspending asset reads on the thread that owns the window and graphics context.
fun main() = runBlocking<Unit> {
    val sample = System.getProperty("arc.sample", "S01")
    val backend = System.getProperty("arc.application", OPENGL)
    val seed = System.getProperty("arc.sample.seed", "0").toInt()
    require(sample.matches(Regex("S(0[1-9]|1[0-9]|2[0-9]|3[0-2]|4[12])"))) { "Unknown sample '$sample'" }
    require(backend.isNotEmpty() && backend.all { it.isLetterOrDigit() || it == '-' }) { "Invalid backend '$backend'" }

    // Keep every result, including failed frames, separate from previous runs.
    val root = File(System.getProperty("arc.sample.output", "build/reports/samples"), "$sample/$seed")
    Files.createDirectories(root.toPath())
    val directory = Files.createTempDirectory(root.toPath(), "$backend-").toFile()
    val report = Properties()
    report["sample"] = sample
    report["seed"] = seed.toString()
    report["backend"] = backend

    val result = runCatching {
        runSample(sample, backend, ControlFrame(seed), directory, report)
    }.onFailure {
        report[STATUS] = "FAILED"
        report[REASON] = it.toString()
    }

    File(directory, "result.properties").bufferedWriter().use { report.store(it, null) }
    println("$sample $backend seed=$seed ${report[STATUS]} ${directory.absolutePath}")
    report.getProperty(REASON)?.let { println(it) }
    result.getOrThrow()
    System.getProperty("arc.sample.manifest")?.let { File(it).writeText(directory.absolutePath) }
}

private suspend fun runSample(sample: String, backend: String, frame: ControlFrame, directory: File, report: Properties) {
    val optional = backend == VULKAN && java.lang.Boolean.getBoolean("arc.sample.optional")
    if (optional && !System.getProperty("arc.vulkan.test", "true").toBooleanStrict()) {
        report[STATUS] = "SKIPPED"
        report[REASON] = "-Parc.vulkan.test=false"
        return
    }

    val application = try {
        startApplication(sample, backend, report)
    } catch (failure: VulkanUnavailableException) {
        if (!optional) throw failure
        report[STATUS] = "UNAVAILABLE"
        report[REASON] = failure.toString()
        return
    }

    try {
        val interactive = (sample == "S05" || sample == "S06") && java.lang.Boolean.getBoolean("arc.sample.interactive")
        application.window.isHidden = !interactive
        check(backend == "auto" || application.backend.name == backend) { "Expected $backend, got ${application.backend.name}" }
        report["backend"] = application.backend.name
        if (sample == "S04") application.verifyDrivers(report)

        application.recordProfile(report)

        application.renderSample(sample, frame, directory, report, interactive)
    } finally {
        application.close()
    }

    report[STATUS] = "PASSED"
}

private fun Application.recordProfile(report: Properties) {
    val device = backend.device
    report["os"] = device.os.name
    report["gpu"] = if (device.gpu.isEmpty()) "unknown" else device.usedGpu.name
    report["version"] = backend.version
    report["window"] = window.backend.name
    report["windowVersion"] = window.backend.version
}

private suspend fun Application.renderSample(
    sample: String,
    frame: ControlFrame,
    directory: File,
    report: Properties,
    interactive: Boolean
) {
    when (sample) {
        "S31", "S32" -> runRayComparison(sample, directory, report)
        "S30" -> runDirectForest(directory, report)
        "S28", "S29" -> runDirectCube(directory, report)
        "S07" -> runSurfaceCycles(frame, directory, report)
        in "S08".."S27", "S41", "S42" -> runGeometry(sample, directory, report)
        "S03" -> runRecovery(frame, directory, report)
        "S05", "S06" -> runCamera(frame, directory, report, interactive)
        else -> runControlFrame(frame, sample, directory, report)
    }
}

private fun Application.runRayComparison(sample: String, directory: File, report: Properties) {
    val caps = renderContext.capabilities
    if (backend.name.startsWith("d3d") && !caps.rayQuery && !caps.rayPipeline) {
        report["fallback"] = "Raster, DXR disabled or unavailable on ${backend.version}"
        runDirectForest(directory, report)
    } else {
        runGeometry(sample, directory, report)
    }
}

private fun Application.runGeometry(sample: String, directory: File, report: Properties) {
    val output = Path(directory.absolutePath)
    GeometrySample(this, backend.name == "opengles") { name, image -> PngSink.write(image, output, "$name.png") }.use {
        when (sample) {
            "S42" -> it.measureForest()
            "S41" -> it.stageVariants()
            "S08" -> it.mutableGeometry()
            "S09" -> it.indexedCube()
            "S10" -> it.instancedForest()
            "S11" -> it.packagedMaterial()
            "S12" -> it.attachments()
            "S13" -> it.unlitModel()
            "S14" -> it.automaticForest()
            "S15" -> it.customEffect()
            else -> it.advancedSample(sample)
        }
        report.putAll(it.report)
    }
}

private fun GeometrySample.advancedSample(sample: String) {
    when (sample) {
        "S16" -> forwardLights()
        "S17" -> shadows()
        "S18" -> effects()
        "S19" -> computedForest()
        "S20" -> chunkBoundary()
        "S21" -> visibility()
        "S22", "S23" -> lightGrid(sample == "S23")
        "S24" -> deferred(::measureGraph)
        "S25" -> rayShadows()
        "S26" -> hybrid()
        "S31" -> queryComparison()
        "S27", "S32" -> pathTracing()
        else -> error("Unknown geometry sample $sample")
    }
}

private fun startApplication(sample: String, backend: String, report: Properties): Application {
    val host = if (System.getProperty("arc.window") == "glfw") "glfw" else "sdl"
    val application = createApplication {
        when {
            sample == "S04" -> configureDrivers(backend, report)
            sample >= "S06" || System.getProperty("arc.window") == "sdl" -> configureDesktop(backend, host)
            sample == "S05" -> configureDesktop(backend, "glfw")
            backend == OPENGL -> OpenGL.preload()
            backend == VULKAN -> Vulkan.preload()
            else -> error("Unknown backend '$backend'")
        }
    }

    application.init()
    return application
}

private suspend fun Application.runControlFrame(frame: ControlFrame, sample: String, directory: File, report: Properties) {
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
