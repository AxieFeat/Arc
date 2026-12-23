@file:kotlin.jvm.JvmName("DirectCheckKt")

package arc.samples

import java.awt.image.BufferedImage
import java.io.File
import java.util.Properties
import javax.imageio.ImageIO
import kotlin.math.abs

/**
 * Compare only the directories written by this run, even when old captures exist.
 *
 * @param args Command line options passed to the sample.
 */
fun main(args: Array<String>) {
    val reports = File(args[0])
    val forest = args.getOrNull(1) == "forest"

    val reference = reports.frames("glfw-vulkan")
    val images = reference.listFiles().orEmpty().filter { it.extension == "png" && !it.name.startsWith("diff-") }
    check(images.size == if (forest) FOREST_COUNT else FRAME_COUNT)
    for (host in listOf("glfw", "sdl")) {
        for (backend in listOf("vulkan", "d3d11", "d3d12")) {
            val actual = reports.frames("$host-$backend")
            val errors = images.sumOf { compare(it, actual.resolve(it.name)) }
            println("$host $backend verified ${images.size} frames, edge differences $errors")
        }
    }
    if (forest) verifyDownlevel(reports.frames("sdl-downlevel"), images)
}

private fun File.frames(name: String) = File(resolve("$name.txt").readText())

private fun verifyDownlevel(actual: File, images: List<File>) {
    val profile = Properties()
    actual.resolve("result.properties").inputStream().use { profile.load(it) }
    check("FL10.0 SM4.0" in profile.getProperty("version"))
    check(profile["culling"] == "cpu" && profile["instancing"] == "true")
    check(profile["compute"] == "false" && profile["maxStorageBuffers"] == "0")
    check(profile["maxIndirectDraws"] == "0" && profile["maxTextureDimension"] == "8192")
    val cpu = images.filter { it.name.endsWith("-cpu.png") }
    check(cpu.size == FOREST_COUNT / 2)
    val errors = cpu.sumOf { compare(it, actual.resolve(it.name)) }
    println("sdl d3d11 FL10.0 verified ${cpu.size} frames, edge differences $errors")
}

@Suppress("MagicNumber") // Use fixed inputs and limits for reproducible driver checks.
private fun compare(reference: File, actual: File): Int {
    val a = ImageIO.read(reference)
    val b = ImageIO.read(actual)
    check(a.width == b.width && a.height == b.height)
    val diff = BufferedImage(a.width, a.height, BufferedImage.TYPE_INT_ARGB)
    var errors = 0
    var interior = 0
    for (y in 0 until a.height) {
        for (x in 0 until a.width) {
            val expected = a.getRGB(x, y)
            val pixel = b.getRGB(x, y)
            if (expected == pixel || CHANNELS.all { abs(((expected ushr it) and 255) - ((pixel ushr it) and 255)) <= 1 }) continue

            errors++
            val edge = x in 1 until a.width - 1 && y in 1 until a.height - 1 &&
                    (-1..1).any { dy -> (-1..1).any { dx -> a.getRGB(x + dx, y + dy) != expected } }
            if (!edge) interior++
            diff.setRGB(x, y, if (edge) 0xffffff00.toInt() else 0xffff0000.toInt())
        }
    }
    if (errors > 0) ImageIO.write(diff, "png", actual.resolveSibling("diff-${actual.name}"))
    check(interior == 0 && errors <= 16) { "$actual has $interior interior differences, $errors total" }
    return errors
}

private const val FOREST_COUNT = 6

private const val FRAME_COUNT = 27

private val CHANNELS = intArrayOf(0, 8, 16, 24)
