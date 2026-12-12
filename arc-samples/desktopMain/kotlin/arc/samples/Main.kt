package arc.samples

import arc.Application
import arc.ArcObjectProvider
import arc.gl.OpenGL
import arc.vk.Vulkan
import arc.vk.VulkanUnavailableException
import kotlinx.io.files.Path
import java.io.File
import java.nio.file.Files
import java.util.Properties
import javax.imageio.ImageIO

private const val OPENGL = "opengl"
private const val VULKAN = "vulkan"
private const val STATUS = "status"
private const val REASON = "reason"

fun main() {
    val sample = System.getProperty("arc.sample", "S01")
    val backend = System.getProperty("arc.application", OPENGL)
    val seed = System.getProperty("arc.sample.seed", "0").toInt()
    require(sample == "S01") { "Unknown sample '$sample'" }
    require(backend == OPENGL || backend == VULKAN) { "Unknown backend '$backend'" }

    // Keep every result, including failed frames, separate from previous runs.
    val root = File(System.getProperty("arc.sample.output", "build/reports/samples"), "$sample/$seed")
    Files.createDirectories(root.toPath())
    val directory = Files.createTempDirectory(root.toPath(), "$backend-").toFile()
    val report = Properties()
    report["sample"] = sample
    report["seed"] = seed.toString()
    report["backend"] = backend

    val result = runCatching {
        runSample(backend, ControlFrame(seed), directory, report)
    }.onFailure {
        report[STATUS] = "FAILED"
        report[REASON] = it.toString()
    }

    File(directory, "result.properties").bufferedWriter().use { report.store(it, null) }
    println("$sample $backend seed=$seed ${report[STATUS]} ${directory.absolutePath}")
    report.getProperty(REASON)?.let { println(it) }
    result.getOrThrow()
}

private fun runSample(backend: String, frame: ControlFrame, directory: File, report: Properties) {
    val optional = backend == VULKAN && java.lang.Boolean.getBoolean("arc.sample.optional")
    if (optional && !System.getProperty("arc.vulkan.test", "true").toBooleanStrict()) {
        report[STATUS] = "SKIPPED"
        report[REASON] = "-Parc.vulkan.test=false"
        return
    }

    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()

    when (backend) {
        OPENGL -> OpenGL.preload()
        VULKAN -> Vulkan.preload()
    }

    val application = Application.find()
    try {
        application.init()
    } catch (failure: VulkanUnavailableException) {
        if (!optional) throw failure
        report[STATUS] = "UNAVAILABLE"
        report[REASON] = failure.toString()
        return
    }

    try {
        application.window.isHidden = true
        check(application.backend.name == backend) { "Expected $backend, got ${application.backend.name}" }

        val device = application.backend.device
        report["os"] = device.os.name
        report["gpu"] = if (device.gpu.isEmpty()) "unknown" else device.usedGpu.name
        report["version"] = application.backend.version
        report["window"] = application.window.backend.name
        report["windowVersion"] = application.window.backend.version

        frame.render(application.renderContext)
        application.screenshot(Path(directory.absolutePath), "frame.png")

        val image = checkNotNull(ImageIO.read(File(directory, "frame.png"))) { "Cannot read frame.png" }
        report["width"] = image.width.toString()
        report["height"] = image.height.toString()

        check(image.width == application.window.width && image.height == application.window.height) {
            "Screenshot size ${image.width} x ${image.height} differs from the framebuffer size"
        }
        check(image.colorModel.hasAlpha()) { "Missing alpha channel in frame.png" }
        frame.verify(image.width, image.height, image::getRGB)
    } finally {
        application.close()
    }

    report[STATUS] = "PASSED"
}
