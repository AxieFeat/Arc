package arc.samples

import arc.Application
import arc.gl.OpenGL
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
fun main() = runBlocking {
    val sample = System.getProperty("arc.sample", "S01")
    val backend = System.getProperty("arc.application", OPENGL)
    val seed = System.getProperty("arc.sample.seed", "0").toInt()
    require(sample in setOf("S01", "S02", "S03", "S04", "S05", "S06")) { "Unknown sample '$sample'" }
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

        val device = application.backend.device
        report["os"] = device.os.name
        report["gpu"] = if (device.gpu.isEmpty()) "unknown" else device.usedGpu.name
        report["version"] = application.backend.version
        report["window"] = application.window.backend.name
        report["windowVersion"] = application.window.backend.version

        when (sample) {
            "S03" -> application.runRecovery(frame, directory, report)
            "S05", "S06" -> application.runCamera(frame, directory, report, interactive)
            else -> application.runControlFrame(frame, sample, directory, report)
        }
    } finally {
        application.close()
    }

    report[STATUS] = "PASSED"
}

private fun startApplication(sample: String, backend: String, report: Properties): Application {
    val application = createApplication {
        when {
            sample == "S04" -> configureDrivers(backend, report)
            sample == "S06" || System.getProperty("arc.window") == "sdl" -> configureDesktop(backend, "sdl")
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

private fun ControlFrame.capture(application: Application, directory: File, name: String, report: Properties) {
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
