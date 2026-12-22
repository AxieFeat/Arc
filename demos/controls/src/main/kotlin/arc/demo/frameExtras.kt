package arc.demo

import arc.graphics.PngSink
import arc.graphics.RgbaImage
import kotlinx.io.files.Path
import java.nio.file.Files
import java.nio.file.StandardCopyOption

private const val RGB_MASK = 0xffffff

fun saveFrame(image: RgbaImage, folder: String) {
    val initial = image.argb(image.width / 2, 0) and RGB_MASK
    check((0 until image.height).any { row ->
        (image.width / 3 until image.width).any { column -> image.argb(column, row) and RGB_MASK != initial }
    }) { "The scene produced a uniform frame" }

    val destination = Files.createDirectories(java.nio.file.Path.of(folder))
    val scene = System.getProperty("arc.scene")
    val temporary = "$scene-${System.nanoTime()}.png"

    PngSink.write(image, Path(folder), temporary)
    Files.move(destination.resolve(temporary), destination.resolve("$scene.png"), StandardCopyOption.REPLACE_EXISTING)
}
