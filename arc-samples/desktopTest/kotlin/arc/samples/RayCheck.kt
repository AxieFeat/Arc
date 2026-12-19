package arc.samples

import java.io.File
import java.util.Properties
import javax.imageio.ImageIO
import kotlin.math.abs

private fun File.properties() = Properties().apply {
    resolve("result.properties").bufferedReader().use { load(it) }
}

@Suppress("MagicNumber")
fun main(args: Array<String>) {
    val reports = File(args.single())
    fun frames(name: String) = File(reports.resolve("$name.txt").readText())

    for (sample in listOf("S31", "S32")) {
        val vk = frames("$sample-vulkan")
        val dx = frames("$sample-d3d12")
        val reference = vk.properties()
        val actual = dx.properties()
        check(reference["gpu"] == actual["gpu"] && reference["seed"] == actual["seed"])
        check(frames("$sample-d3d11").properties().containsKey("fallback"))
        val limited = frames("$sample-compatible").properties()
        if (sample == "S31") {
            check(limited.containsKey("fallback"))
            val hits = reference.stringPropertyNames().filter { it.endsWith("-hit-hash") }
            check(hits.size == 6)
            for (key in hits) check(reference[key] == actual[key]) { "$key differs between Vulkan and DXR" }
            println("Identical hit IDs for ${hits.size} query passes")
        } else {
            check(limited["requiredPipelineError"] == "Ray tracing pipeline unavailable")
            check(!limited.containsKey("sbt") && reference.containsKey("sbt") && actual.containsKey("sbt"))
            check(reference["history"] == actual["history"])
        }
        for (frame in vk.listFiles().orEmpty().filter { it.extension == "png" }) {
            val error = meanDifference(frame, dx.resolve(frame.name))
            println("$sample ${frame.name} mean absolute RGB error $error")
            check(error <= if (sample == "S31") 1.0 else 4.0)
        }
    }
}

@Suppress("MagicNumber")
private fun meanDifference(reference: File, actual: File): Double {
    val a = ImageIO.read(reference)
    val b = ImageIO.read(actual)
    check(a.width == b.width && a.height == b.height)
    var error = 0L
    for (y in 0 until a.height) {
        for (x in 0 until a.width) {
            val left = a.getRGB(x, y)
            val right = b.getRGB(x, y)
            for (shift in 0..16 step 8) error += abs(((left ushr shift) and 255) - ((right ushr shift) and 255))
        }
    }
    return error / (a.width * a.height * 3.0)
}
